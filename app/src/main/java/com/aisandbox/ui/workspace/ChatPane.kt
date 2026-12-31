package com.aisandbox.ui.workspace

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aisandbox.agent.PreferenceProposal
import com.aisandbox.data.db.MessageEntity
import com.aisandbox.data.db.ThreadEntity
import com.aisandbox.data.db.ThreadStatus
import com.aisandbox.ui.preview.PreviewPane
import design.forge.forgeColors
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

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
    val draft by vm.draft.collectAsState()
    val allThreads by vm.allThreads.collectAsState()
    val pendingApprovals by vm.pendingApprovals.collectAsState()
    val proposal by vm.proposal.collectAsState()
    val distilling by vm.distilling.collectAsState()
    val listState = rememberLazyListState()

    /* An artifact tapped in the chat opens the preview OVER the chat, with a
       back arrow top-left. The system back gesture closes it too. */
    var openArtifact by remember(vm) { mutableStateOf<String?>(null) }
    var showThreads by remember(vm) { mutableStateOf(false) }
    var showCheckpoints by remember(vm) { mutableStateOf(false) }

    val artifactPath = openArtifact
    if (artifactPath != null) {
        BackHandler { openArtifact = null }
        ArtifactOverlay(vm = vm, path = artifactPath, onClose = { openArtifact = null })
        return
    }

    if (showThreads) {
        BackHandler { showThreads = false }
        ThreadSheet(
            threads = allThreads,
            currentId = thread?.id,
            onClose = { showThreads = false },
        )
        return
    }

    if (showCheckpoints) {
        BackHandler { showCheckpoints = false }
        CheckpointOverlay(vm = vm, onClose = { showCheckpoints = false })
        return
    }

    val visibleMessages = remember(messages) {
        messages.filter { m ->
            if (m.role == "user" && m.content?.startsWith("[auto]") == true) false else true
        }
    }

    val subagentCount = remember(allThreads, thread?.id) {
        allThreads.count { it.parentThreadId == thread?.id }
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (loaded) (thread?.title ?: project?.name ?: "Conversation") else " ",
                        style = MaterialTheme.typography.title,
                        color = c.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (loaded && isRunning) {
                        Spacer(Modifier.width(8.dp))
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = c.textMuted,
                        )
                    }
                }
                Text(
                    when {
                        !loaded -> "Loading…"
                        isRunning -> "Working…"
                        thread?.kind?.name == "WORKER" -> "Worker thread"
                        else -> "Ready"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted,
                )
            }
            /* A snapshot of the folder is taken before every run: one tap lists
               them and can roll the folder back. */
            IconButton(onClick = { showCheckpoints = true }) {
                Icon(Icons.Rounded.History, contentDescription = "Checkpoints", tint = c.textMuted)
            }
            /* Threads live here now rather than in their own tab: one tap shows
               this chat's threads and any sub-agent chats it spawned. */
            Row(
                Modifier.clickable { showThreads = true }.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.AccountTree, contentDescription = "Threads", tint = c.textMuted)
                if (subagentCount > 0) {
                    Spacer(Modifier.width(3.dp))
                    Text(
                        subagentCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textMuted,
                    )
                }
            }
            if (loaded && project?.folderUri == null && onGrantFolder != null) {
                TextButton(onClick = onGrantFolder) { Text("Grant", color = c.text) }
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
                    items(visibleMessages, key = { it.id }) { msg ->
                        MessageRow(
                            msg = msg,
                            onOpenArtifact = { openArtifact = it },
                            canRetry = msg.role == "assistant" && !isRunning && msg.id == visibleMessages.lastOrNull()?.id,
                            onRetry = { vm.retry() },
                        )
                    }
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

        /* A tool that needs approval suspends the run right there in the middle
           of the loop — isRunning is still true — so the card sits outside the
           message list, above the composer, where the "Thinking…" row cannot
           hide it and the scroll logic is untouched. */
        if (pendingApprovals.isNotEmpty()) {
            Column(Modifier.fillMaxWidth()) {
                pendingApprovals.values.forEach { pending ->
                    ApprovalCard(
                        pending = pending,
                        onApprove = { vm.resolveApproval(pending.id, true) },
                        onDeny = { vm.resolveApproval(pending.id, false) },
                    )
                }
            }
        }

        /* End of chat: the agent called core.finish_task and nothing is running,
           so offer to fold what was learned into the master preferences. It
           costs a model call, so it is an affordance rather than automatic, and
           the result waits for Accept before anything is written. */
        val proposed = proposal
        if (!isRunning && thread?.status == ThreadStatus.DONE) {
            when {
                proposed != null -> PreferenceProposalCard(
                    proposal = proposed,
                    onAccept = vm::acceptProposal,
                    onDismiss = vm::dismissProposal,
                )
                distilling -> Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = c.textMuted,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Looking for standing preferences…",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textMuted,
                    )
                }
                else -> Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Something to remember from this chat?",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textMuted,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = vm::proposePreferences) { Text("Check", color = c.text) }
                }
            }
        }

        HorizontalDivider(color = c.border)
        Row(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(10.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = vm::setDraft,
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
                    onClick = { if (draft.isNotBlank()) vm.send(draft.trim()) },
                    enabled = draft.isNotBlank() && loaded,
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
private fun ThreadSheet(
    threads: List<ThreadEntity>,
    currentId: String?,
    onClose: () -> Unit,
) {
    val c = forgeColors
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
                "Threads in this chat",
                style = MaterialTheme.typography.title,
                color = c.text,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
        }
        HorizontalDivider(color = c.border)

        if (threads.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No threads yet", style = MaterialTheme.typography.body, color = c.textMuted)
            }
            return
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(threads, key = { it.id }) { t ->
                val depth = depthOf(t, threads)
                Surface(
                    onClick = onClose,
                    shape = RoundedCornerShape(12.dp),
                    color = if (t.id == currentId) c.primarySoft else c.surface,
                    modifier = Modifier.fillMaxWidth().padding(start = (depth * 18).dp),
                ) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (t.kind.name == "WORKER") Icons.Rounded.SubdirectoryArrowRight else Icons.Rounded.Chat,
                            contentDescription = null,
                            tint = c.textMuted,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                t.title,
                                style = MaterialTheme.typography.title,
                                color = c.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                t.status.name.lowercase().replaceFirstChar { it.titlecase() },
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textMuted,
                            )
                        }
                        if (t.status == ThreadStatus.RUNNING) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = c.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun depthOf(t: ThreadEntity, all: List<ThreadEntity>): Int {
    var depth = 0
    var cur = t
    while (true) {
        val parent = all.firstOrNull { it.id == cur.parentThreadId } ?: break
        depth++
        cur = parent
        if (depth > 8) break
    }
    return depth
}

@Composable
private fun MessageRow(
    msg: MessageEntity,
    onOpenArtifact: (String) -> Unit,
    canRetry: Boolean,
    onRetry: () -> Unit,
) {
    val artifacts = remember(msg.id) { artifactPathsFrom(msg) }
    Column {
        when {
            msg.role == "tool" -> ToolResultCard(msg)
            msg.role == "assistant" -> AssistantRow(msg, canRetry = canRetry, onRetry = onRetry)
            else -> UserBubble(msg)
        }
        artifacts.forEach { path ->
            ArtifactChip(path = path, onOpen = { onOpenArtifact(path) })
        }
    }
}

private fun artifactPathsFrom(msg: MessageEntity): List<String> {
    val raw = msg.toolCallsJson ?: return emptyList()
    return try {
        val json = Json { ignoreUnknownKeys = true; isLenient = true }
        val arr = json.parseToJsonElement(raw).jsonArray
        arr.mapNotNull { el ->
            val obj = el.jsonObject
            val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (!name.contains("write_file")) return@mapNotNull null
            val argsRaw = obj["argumentsJson"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val path = try {
                json.parseToJsonElement(argsRaw).jsonObject["path"]?.jsonPrimitive?.contentOrNull
            } catch (t: Throwable) { null }
            when {
                path == null -> null
                path.endsWith(".html", ignoreCase = true) -> path
                path.endsWith(".htm", ignoreCase = true) -> path
                else -> null
            }
        }.distinct()
    } catch (t: Throwable) {
        emptyList()
    }
}

@Composable
private fun ArtifactChip(path: String, onOpen: () -> Unit) {
    val c = forgeColors
    Surface(
        onClick = onOpen,
        color = c.surfaceSunken,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.Web,
                contentDescription = null,
                tint = c.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    path.substringAfterLast('/'),
                    style = MaterialTheme.typography.title,
                    color = c.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Artifact · tap to open",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.textMuted)
        }
    }
}

@Composable
private fun ArtifactOverlay(
    vm: WorkspaceViewModel,
    path: String,
    onClose: () -> Unit,
) {
    val c = forgeColors
    val session by vm.previewSession.collectAsState()
    val logs by vm.consoleLogs.collectAsState()
    val project by vm.project.collectAsState()
    var showConsole by remember { mutableStateOf(false) }

    LaunchedEffect(path) { vm.startPreviewWithEntry(path) }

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
                path,
                style = MaterialTheme.typography.title,
                color = c.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            IconButton(onClick = { showConsole = !showConsole }) {
                Icon(
                    Icons.Rounded.Terminal,
                    contentDescription = "Console",
                    tint = if (showConsole) c.text else c.textMuted,
                )
            }
            IconButton(onClick = { vm.startPreviewWithEntry(path) }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = c.textMuted)
            }
        }
        HorizontalDivider(color = c.border)
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            PreviewPane(
                session = session,
                hasFolder = project?.folderUri != null,
                consoleLogs = logs,
                showConsole = showConsole,
                onConsoleLog = vm::handleConsoleLog,
                onStart = { vm.startPreviewWithEntry(path) },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun UserBubble(msg: MessageEntity) {
    val c = forgeColors
    val clipboard = LocalClipboardManager.current
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Surface(
            color = c.primarySoft,
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = 20.dp,
                bottomEnd = 4.dp,
            ),
            modifier = Modifier.widthIn(max = 460.dp),
        ) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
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
                SelectionContainer {
                    Text(
                        msg.content ?: "",
                        style = MaterialTheme.typography.body,
                        color = c.text,
                    )
                }
            }
        }
    }
}

@Composable
private fun AssistantRow(msg: MessageEntity, canRetry: Boolean, onRetry: () -> Unit) {
    val c = forgeColors
    val clipboard = LocalClipboardManager.current
    var reasoningExpanded by remember(msg.id) { mutableStateOf(false) }

    val hasContent = !msg.content.isNullOrBlank()
    val hasReasoning = !msg.reasoning.isNullOrBlank()
    val hasToolCalls = !msg.toolCallsJson.isNullOrBlank()

    if (!hasContent && !hasReasoning && hasToolCalls) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            Text(
                "→ calling tools…",
                style = MaterialTheme.typography.labelSmall,
                color = c.textMuted,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        return
    }

    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        Surface(
            color = c.surface,
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = 4.dp,
                bottomEnd = 20.dp,
            ),
            modifier = Modifier.widthIn(max = 460.dp),
        ) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "homunculus",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textMuted,
                        modifier = Modifier.weight(1f),
                    )
                    if (canRetry) {
                        IconButton(onClick = onRetry, modifier = Modifier.size(28.dp)) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "Try again",
                                tint = c.textMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = { clipboard.setText(AnnotatedString(msg.content ?: msg.reasoning ?: "")) },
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
                if (hasReasoning) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { reasoningExpanded = !reasoningExpanded }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (reasoningExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = c.textMuted,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "💭 Thinking",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textMuted,
                        )
                    }
                    AnimatedVisibility(visible = reasoningExpanded) {
                        SelectionContainer {
                            Text(
                                msg.reasoning ?: "",
                                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                color = c.textMuted,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                    }
                }
                if (hasContent) {
                    val raw = msg.content ?: ""
                    val maxLen = 6000
                    val text = if (raw.length > maxLen) raw.take(maxLen) + "\n… (truncated)" else raw
                    SelectionContainer {
                        Text(
                            text,
                            style = MaterialTheme.typography.body,
                            color = c.text,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolResultCard(msg: MessageEntity) {
    val c = forgeColors
    var expanded by remember(msg.id) { mutableStateOf(false) }
    val content = msg.content ?: "(no output)"
    val truncated = content.length > 200
    val preview = if (truncated && !expanded) content.take(200) + "…" else content
    val isError = content.startsWith("ERROR:", ignoreCase = true)

    val clipboard = LocalClipboardManager.current

    Surface(
        color = c.surfaceSunken,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "🔧 tool · ${msg.toolCallId?.take(12) ?: ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isError) c.dangerText else c.textMuted,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { clipboard.setText(AnnotatedString(content)) },
                    modifier = Modifier.size(24.dp),
                ) {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = "Copy",
                        tint = c.textMuted,
                        modifier = Modifier.size(14.dp),
                    )
                }
                if (truncated) {
                    IconButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.size(24.dp),
                    ) {
                        Icon(
                            if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (expanded) "Collapse" else "Expand",
                            tint = c.textMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            SelectionContainer {
                Text(
                    preview,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = if (isError) c.dangerText else c.text,
                )
            }
        }
    }
}

/* Same kind of decision as ApprovalCard, so the same look: the distilled
   document is shown before it is written, and nothing touches the master
   preferences row until Accept. */
@Composable
private fun PreferenceProposalCard(
    proposal: PreferenceProposal,
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = forgeColors
    val clipboard = LocalClipboardManager.current
    var expanded by remember(proposal.proposedContent) { mutableStateOf(false) }

    val raw = proposal.proposedContent
    val cap = if (expanded) 4000 else 600
    val shown = if (raw.length > cap) raw.take(cap) + "\n…" else raw
    val clippable = raw.length > 600

    Surface(
        color = c.primarySoft,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Settings,
                    contentDescription = null,
                    tint = c.primary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Standing preferences",
                    style = MaterialTheme.typography.title,
                    color = c.text,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(
                    onClick = { clipboard.setText(AnnotatedString(raw)) },
                    modifier = Modifier.size(24.dp),
                ) {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = "Copy",
                        tint = c.textMuted,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            if (proposal.rationale.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    proposal.rationale,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(8.dp))
            Surface(
                color = c.surfaceSunken,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SelectionContainer {
                    Text(
                        shown.ifBlank { "(empty document)" },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.text,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
            if (clippable) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "Show less" else "Show more", color = c.textMuted)
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Written to your master preferences for every future chat.",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textMuted,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = onDismiss) { Text("Dismiss", color = c.text) }
                Spacer(Modifier.width(4.dp))
                Button(
                    onClick = onAccept,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.primary,
                        contentColor = c.onPrimary,
                    ),
                ) { Text("Accept") }
            }
        }
    }
}
