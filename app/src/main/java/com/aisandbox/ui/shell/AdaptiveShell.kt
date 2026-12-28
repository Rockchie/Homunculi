package com.aisandbox.ui.shell

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker

@Composable
fun rememberFoldingFeature(): FoldingFeature? {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() } ?: return null
    val tracker = remember(activity) { WindowInfoTracker.getOrCreate(activity) }
    val layoutInfo by tracker.windowLayoutInfo(activity).collectAsState(initial = null)
    return layoutInfo?.displayFeatures?.filterIsInstance<FoldingFeature>()?.firstOrNull()
}

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@Composable
fun AdaptiveShell(
    chatPane: @Composable () -> Unit,
    filesPane: @Composable () -> Unit,
    previewPane: @Composable () -> Unit,
) {
    val folding = rememberFoldingFeature()
    val widthDp = LocalConfiguration.current.screenWidthDp
    val isHalfOpened = folding?.state == FoldingFeature.State.HALF_OPENED
    val isHorizontal = folding?.orientation == FoldingFeature.Orientation.HORIZONTAL

    when {
        isHalfOpened && isHorizontal -> Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { previewPane() }
            HorizontalDivider(Modifier.padding(vertical = 2.dp))
            Row(Modifier.weight(1f)) {
                Box(Modifier.weight(1f)) { chatPane() }
                VerticalDivider(Modifier.padding(horizontal = 2.dp))
                Box(Modifier.weight(1f)) { filesPane() }
            }
        }
        isHalfOpened -> Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { chatPane() }
            VerticalDivider(Modifier.padding(horizontal = 2.dp))
            Column(Modifier.weight(1f)) {
                Box(Modifier.weight(1.5f)) { previewPane() }
                HorizontalDivider(Modifier.padding(vertical = 2.dp))
                Box(Modifier.weight(1f)) { filesPane() }
            }
        }
        widthDp >= 840 -> Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { chatPane() }
            VerticalDivider()
            Box(Modifier.weight(1f)) { filesPane() }
            VerticalDivider()
            Box(Modifier.weight(1.2f)) { previewPane() }
        }
        widthDp >= 600 -> TwoPane(chatPane, filesPane, previewPane)
        else -> SinglePane(chatPane, filesPane, previewPane)
    }
}

@Composable
private fun TwoPane(chat: @Composable () -> Unit, files: @Composable () -> Unit, preview: @Composable () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) { chat() }
        VerticalDivider()
        Column(Modifier.weight(1f)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Files") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Preview") })
            }
            Box(Modifier.fillMaxSize()) { if (tab == 0) files() else preview() }
        }
    }
}

@Composable
private fun SinglePane(chat: @Composable () -> Unit, files: @Composable () -> Unit, preview: @Composable () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when (tab) { 0 -> chat(); 1 -> files(); 2 -> preview() }
        }
        NavigationBar {
            NavigationBarItem(selected = tab == 0, onClick = { tab = 0 },
                icon = { Text("C") }, label = { Text("Chat") })
            NavigationBarItem(selected = tab == 1, onClick = { tab = 1 },
                icon = { Text("F") }, label = { Text("Files") })
            NavigationBarItem(selected = tab == 2, onClick = { tab = 2 },
                icon = { Text("P") }, label = { Text("Preview") })
        }
    }
}
