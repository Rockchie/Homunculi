package com.aisandbox.ui.preview

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.aisandbox.preview.PreviewManager

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PreviewPane(
    session: PreviewManager.PreviewSession?,
    onConsoleLog: (String) -> Unit,
) {
    if (session == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No active preview")
        }
        return
    }

    var lastNonce by remember(session.projectId) { mutableIntStateOf(session.reloadNonce) }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                addJavascriptInterface(ConsoleBridge(onConsoleLog), "AiSandboxBridge")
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
                view.loadUrl(session.url)
            }
        },
    )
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
