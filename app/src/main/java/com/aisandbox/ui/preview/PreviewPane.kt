package com.aisandbox.ui.preview

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aisandbox.preview.PreviewManager
import com.aisandbox.ui.workspace.PaneHeader

@Composable
fun PreviewPane(
    session: PreviewManager.PreviewSession?,
    hasFolder: Boolean,
    consoleLogs: List<String>,
    onConsoleLog: (String) -> Unit,
    onStart: () -> Unit,
    onRefresh: () -> Unit,
    onStop: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        PaneHeader(
            title = "Preview",
            subtitle = session?.url ?: if (hasFolder) "Not running" else "Grant a folder first",
            actions = {
                if (session != null) {
                    TextButton(onClick = onRefresh) { Text("↻") }
                    TextButton(onClick = onStop) { Text("■") }
                } else if (hasFolder) {
                    TextButton(onClick = onStart) { Text("▶ Start") }
                }
            },
        )
        HorizontalDivider()

        if (session == null) {
            Box(
                Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp),
                ) {
                    Text("No active preview", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (hasFolder) "Start preview to run index.html from the granted folder."
                        else "Grant a project folder first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (hasFolder) {
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onStart) { Text("Start preview") }
                    }
                }
            }
        } else {
            var showConsole by remember { mutableStateOf(false) }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                key(session.projectId) {
                    PreviewWebView(
                        session = session,
                        onConsoleLog = onConsoleLog,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { showConsole = !showConsole }) {
                    Text(if (showConsole) "Hide console (${consoleLogs.size})" else "Console (${consoleLogs.size})")
                }
            }

            if (showConsole) {
                HorizontalDivider()
                ConsolePanel(
                    logs = consoleLogs,
                    onClear = onClearLogs,
                    modifier = Modifier.fillMaxWidth().height(140.dp),
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun PreviewWebView(
    session: PreviewManager.PreviewSession,
    onConsoleLog: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var lastNonce by remember(session.projectId) { mutableIntStateOf(session.reloadNonce) }
    val currentOnConsoleLog by rememberUpdatedState(onConsoleLog)

    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.cacheMode = WebSettings.LOAD_NO_CACHE

                addJavascriptInterface(
                    ConsoleBridge { line -> currentOnConsoleLog(line) },
                    "AiSandboxBridge",
                )

                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        view?.evaluateJavascript(CONSOLE_PATCH_JS, null)
                    }
                }
                loadUrl(session.url)
            }
        },
        update = { view ->
            if (session.reloadNonce != lastNonce) {
                lastNonce = session.reloadNonce
                view.clearCache(true)
                view.loadUrl(session.url)
            }
        },
    )
}

@Composable
private fun ConsolePanel(
    logs: List<String>,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) listState.animateScrollToItem(logs.lastIndex)
    }
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Console", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onClear) { Text("Clear") }
        }
        HorizontalDivider()
        if (logs.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "No console output",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(logs) { _, line ->
                    Text(
                        line,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                        ),
                        color = if (line.contains("[error]")) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

private class ConsoleBridge(private val onLog: (String) -> Unit) {
    @JavascriptInterface fun log(msg: String) { onLog("[log] $msg") }
    @JavascriptInterface fun warn(msg: String) { onLog("[warn] $msg") }
    @JavascriptInterface fun error(msg: String) { onLog("[error] $msg") }
}

private const val CONSOLE_PATCH_JS = """
(function() {
  if (window.__aiSandboxPatched) return;
  window.__aiSandboxPatched = true;
  function fmt(args) {
    return Array.from(args).map(function(x) {
      try { return typeof x === 'object' ? JSON.stringify(x) : String(x); }
      catch (e) { return String(x); }
    }).join(' ');
  }
  const oLog = console.log, oWarn = console.warn, oErr = console.error;
  console.log   = function() { window.AiSandboxBridge.log(fmt(arguments));   oLog.apply(console, arguments); };
  console.warn  = function() { window.AiSandboxBridge.warn(fmt(arguments));  oWarn.apply(console, arguments); };
  console.error = function() { window.AiSandboxBridge.error(fmt(arguments)); oErr.apply(console, arguments); };
  window.addEventListener('error', function(e) {
    window.AiSandboxBridge.error('Uncaught: ' + e.message);
  });
  window.addEventListener('unhandledrejection', function(e) {
    window.AiSandboxBridge.error('Unhandled rejection: ' + (e.reason && e.reason.message || e.reason));
  });
})();
"""
