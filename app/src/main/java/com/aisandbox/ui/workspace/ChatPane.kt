package com.aisandbox.ui.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aisandbox.data.db.MessageEntity
import com.aisandbox.data.db.ThreadStatus
import design.forge.forgeColors

@Composable
fun ChatPane(
    vm: WorkspaceViewModel,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onGrantFolder: (() -> Unit)? = null,
) {
    val c = forgeColors
    val messages by vm.messages.collectAsState()
    val isRunning by vm.isRunning.collectAsState()
    val pendingTool by vm.pendingTool.collectAsState()
    val error by vm.error.collectAsState()
    val project by vm.project.collectAsState()
    val thread by vm.thread.collectAsState()
    val loaded by vm.loaded.collectAsState()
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

    val statusLine: String? = remember(thread?.status, isRunning, visibleMessages.size) {
        if (isRunning) return@remember null
        if (visibleMessages.isEmpty()) return@remember null
        when (thread?.status) {
            ThreadStatus.DONE -> "Done"
            ThreadStatus.WAITING_ON_YOU -> "Paused — reply \"continue\" to keep going"
            ThreadStatus.CANCELLED -> "Cancelled"
            ThreadStatus.FAILED -> "Failed"
            else -> null
        }
    }

    var firstScrollPending by remember(vm) { mutableStateOf(true) }
    LaunchedEffect(visibleMessages.size, isRunning, statusLine) {
        val target = visibleMessages.size + (if (isRunning) 1 else 0) + (if (statusLine != null) 1 else 0)
        if (target > 0) {
            if (firstScrollPending) {
                listState.scrollToItem(target - 1)
                firstScrollPending = false
            } else {
                listState.animateScrollToItem(target - 1)
            }
        }
    }

    Column(modifier.fillMaxSize().background(c.surfacePage)) {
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
                    if (loaded) (project?.name ?: "Conversation") else " ",
                    style = MaterialTheme.typography.title,
                    color = c.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    when {
                        !loaded -> "Loading…"
                        isRunning -> "Working…"
                        else -> "Ready"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted,
                )
            }
            if (loaded && project?.folderUri == null && onGrantFolder != null) {
                TextButton(onClick = onGrantFolder) { Text("Grant", color = c.text) }
            }
            TextButton(onClick = { showTools = !showTools }) {
                Text(if (showTools) "Hide tools" else "Tools", color = c.textMuted)
            }
        }
        HorizontalDivider(color = c.border)

        error?.let { msg ->
            Surface(
                color = c.dangerSoft,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(8.dp),
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        msg,
                        color = c.dangerText,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = vm::clearError) { Text("Dismiss", color = c.dangerText) }
                }
            }
        }

        when {
            !loaded -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = c.textMuted,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            visibleMessages.isEmpty() && !isRunning -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Text("No messages yet", style = MaterialTheme.typography.title, color = c.text)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Ask the agent to build something.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textMuted,
                        )
                    }
                }
            }
            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(visibleMessages, key = { it.id }) { msg -> ForgeMessageBubble(msg) }
                    if (isRunning) {
                        item(key = "running") {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = c.text,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    pendingTool?.let { "Running $it" } ?: "Thinking…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textMuted,
                                )
                            }
                        }
                    }
                    if (statusLine != null) {
                        item(key = "status_line") {
                            Text(
                                "— $statusLine —",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textMuted,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = c.border)
        Row(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(10.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Message agent…", color = c.textSubtle) },
                enabled = !isRunning,
                maxLines = 5,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = c.surfaceSunken,
                    unfocusedContainerColor = c.surfaceSunken,
                    focusedBorderColor = c.text,
                    unfocusedBorderColor = c.borderStrong,
                    focusedTextColor = c.text,
                    unfocusedTextColor = c.text,
                    cursorColor = c.text,
                ),
            )
            Spacer(Modifier.width(8.dp))
            if (isRunning) {
                FilledTonalButton(
                    onClick = vm::stop,
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = c.danger,
                        contentColor = c.onDanger,
                    ),
                ) { Icon(Icons.Rounded.Stop, contentDescription = "Stop") }
            } else {
                Button(
                    onClick = {
                        if (input.isNotBlank()) {
                            vm.send(input.trim())
                            input = ""
                        }
                    },
                    enabled = input.isNotBlank() && loaded,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.primary,
                        contentColor = c.onPrimary,
                    ),
                ) { Icon(Icons.Rounded.Send, contentDescription = "Send") }
            }
        }
    }
}

@Composable
private fun ForgeMessageBubble(msg: MessageEntity) {
    val c = forgeColors
    val isUser = msg.role == "user"
    val isTool = msg.role == "tool"
    val clipboard = LocalClipboardManager.current

    Box(
        Modifier.fillMaxWidth(),
        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Surface(
            color = when {
                isUser -> c.primarySoft
                isTool -> c.surfaceSunken
                else -> c.surface
            },
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (isUser) 20.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 20.dp,
            ),
            modifier = Modifier.widthIn(max = 460.dp),
        ) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (isTool) {
                        Text(
                            "tool",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textMuted,
                            modifier = Modifier.weight(1f),
                        )
                    } else if (!isUser) {
                        Text(
                            "homunculus",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textMuted,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    IconButton(
                        onClick = { clipboard.setText(AnnotatedString(msg.content ?: "")) },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = "Copy",
                            tint = c.textMuted,
                            modifier = Modifier.size(16.dp),
                        )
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
                            MaterialTheme.typography.body
                        },
                        color = c.text,
                    )
                }
            }
        }
    }
}
