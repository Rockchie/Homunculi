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
    modifier: Modifier = Modifier,
) {
    val folding = rememberFoldingFeature()
    val widthDp = LocalConfiguration.current.screenWidthDp
    val isHalfOpened = folding?.state == FoldingFeature.State.HALF_OPENED
    val isHorizontal = folding?.orientation == FoldingFeature.Orientation.HORIZONTAL

    when {
        isHalfOpened && isHorizontal -> Column(modifier.fillMaxSize()) {
            Surface(Modifier.weight(1f).fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
                previewPane()
            }
            HorizontalDivider(Modifier.padding(vertical = 2.dp))
            Row(Modifier.weight(1f).fillMaxWidth()) {
                Surface(Modifier.weight(1f).fillMaxHeight(), color = MaterialTheme.colorScheme.surface) {
                    chatPane()
                }
                VerticalDivider(Modifier.padding(horizontal = 2.dp))
                Surface(Modifier.weight(1f).fillMaxHeight(), color = MaterialTheme.colorScheme.surface) {
                    filesPane()
                }
            }
        }
        isHalfOpened -> Row(modifier.fillMaxSize()) {
            Surface(Modifier.weight(1f).fillMaxHeight(), color = MaterialTheme.colorScheme.surface) {
                chatPane()
            }
            VerticalDivider(Modifier.padding(horizontal = 2.dp))
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Surface(Modifier.weight(1.5f).fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
                    previewPane()
                }
                HorizontalDivider(Modifier.padding(vertical = 2.dp))
                Surface(Modifier.weight(1f).fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
                    filesPane()
                }
            }
        }
        widthDp >= 840 -> Row(modifier.fillMaxSize()) {
            Surface(Modifier.weight(1.1f).fillMaxHeight(), color = MaterialTheme.colorScheme.surface) {
                chatPane()
            }
            VerticalDivider()
            Surface(Modifier.weight(1.0f).fillMaxHeight(), color = MaterialTheme.colorScheme.surface) {
                filesPane()
            }
            VerticalDivider()
            Surface(Modifier.weight(1.3f).fillMaxHeight(), color = MaterialTheme.colorScheme.surface) {
                previewPane()
            }
        }
        widthDp >= 600 -> TwoPane(chatPane, filesPane, preview
