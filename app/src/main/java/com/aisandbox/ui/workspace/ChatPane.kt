package com.aisandbox.ui.workspace

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aisandbox.data.db.MessageEntity

@Composable
fun ChatPane(
    vm: WorkspaceViewModel,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onGrantFolder: (() -> Unit)? = null,
) {
    val messages by vm.messages.collectAsState()
    val isRunning by vm.isRunning.collectAsState()
    val pendingTool by vm.pendingTool.collectAsState()
    val error by vm.error.collectAsState()
    val project by vm.project.collectAsState()
    var input by remember { mutableStateOf("") }
    var showTools by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val visibleMessages = remember(messages, showTools) {
        messages.filter { m ->
            when {
                m.role == "tool" -> showTools
                m.role == "assistant" -> !m.content.isNullOrBlank()
                m.role == "user" && m.content?.startsWith("[auto]") == true -> false
                else -> true
            }
        }
    }

    LaunchedEffect(visibleMessages.size, isRunning) {
        val target = visibleMessages.size + if (isRunning) 1 else 0
        if (target > 0) listState.animateScrollToItem(target - 1)
    }

    Column(modifier.fillMaxSize()) {
        PaneHeader(
            title = project?.name ?: "Conversation",
            subtitle = if (isRunning) "Working…" else "Ready",
            onBack = onBack,
            actions = {
                if (project?.folderUri == null && onGrantFolder != null) {
                    TextButton(onClick = onGrantFolder) { Text("Grant") }
                }
                TextButton(onClick = { showTools = !showTools }) {
                    Text(if (showTools) "Hide tools" else "Show tools")
                }
            },
        )
        HorizontalDivider()

        error?.let { msg ->
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                shape = RoundedCornerShape(10.dp),
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        msg,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = vm::clearError) { Text("Dismiss") }
                }
            }
        }

        if (visibleMessages.isEmpty() && !isRunning) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp),
                ) {
                    Text("No messages yet", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Ask the agent to create a project or edit files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(visibleMessages, key = { it.id }) { msg -> MessageBubble(msg) }
                if (isRunning) {
                    item(key = "running") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(4.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                pendingTool?.let { "Running $it" } ?: "Thinking…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider()
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(10.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Message agent…") },
                    enabled = !isRunning,
                    maxLines = 5,
                    shape = RoundedCornerShape(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                if (isRunning) {
                    Button(
                        onClick = vm::stop,
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                        ),
                    ) { Text("Stop") }
                } else {
                    Button(
                        onClick = {
                            if (input.isNotBlank()) {
                                vm.send(input.trim())
                                input = ""
                            }
                        },
                        enabled = input.isNotBlank(),
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    ) { Text("Send") }
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(msg: MessageEntity) {
    val isUser = msg.role == "user"
    val isTool = msg.role == "tool"
    val alignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    val clipboard = LocalClipboardManager.current

    Box(Modifier.fillMaxWidth(), contentAlignment = alignment) {
        Surface(
            color = when {
                isUser -> MaterialTheme.colorScheme.primaryContainer
                isTool -> MaterialTheme.colorScheme.surfaceVariant
                else -> MaterialTheme.colorScheme.secondaryContainer
            },
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp,
            ),
            modifier = Modifier.widthIn(max = 460.dp),
        ) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isTool) {
                        Text(
                            "tool · ${msg.toolCallId ?: ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else if (!isUser) {
                        Text(
                            "homunculus",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(msg.content ?: ""))
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(26.dp),
                    ) {
                        Text("Copy", style = MaterialTheme.typography.labelSmall)
                    }
                }
                val raw = msg.content?.takeIf { it.isNotBlank() }
                    ?: if (isTool) "(no output)" else ""
                val maxLen = if (isTool) 2000 else 6000
                val text = if (raw.length > maxLen) raw.take(maxLen) + "\n… (truncated)" else raw
                SelectionContainer {
                    Text(
                        text,
                        style = if (isTool) {
                            MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                    )
                }
            }
        }
    }
}
