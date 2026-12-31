package com.aisandbox.modules

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.aisandbox.server.LocalWebServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/* Runs a module's JavaScript as a tool call.

   The module declares, in its manifest:

     "tools": [ { "name": "batch", "description": "…",
                  "parametersJson": "…", "handler": "runBatch" } ]

   and defines the handler on its page:

     window.__harnessTools = {
       runBatch: function (argsJson) { … return "text" | Promise<string> }
     };

   The handler receives the tool arguments as a JSON string and returns a
   string (or a promise of one). A rejected promise / thrown error comes back
   to the agent as an ERROR: tool result.

   Two things this fixes at once:

   - A module becomes a native tool: it shows up in the agent's tool list and
     is called like any other tool, instead of being a side app the agent can
     only read the logs of.
   - The WebView is created ONCE per module and reused for every call, never
     attached to a view tree. Creating and destroying a WebView per call is
     what caused the black flash on Samsung (known issue #1).

   Nothing here grants anything: a module only exposes tools if it declares
   the "agent.tools" permission, and only the handlers it names. */
class ModuleToolBridge(
    private val moduleRegistry: ModuleRegistry,
    private val appContext: Context,
) {
    private class Session(
        val moduleId: String,
        val webView: WebView,
        val server: LocalWebServer,
    ) {
        @Volatile var ready: Boolean = false
    }

    private val handler = Handler(Looper.getMainLooper())
    private val pending = ConcurrentHashMap<String, CompletableDeferred<Pair<Boolean, String>>>()
    private val sessions = ConcurrentHashMap<String, Session>()

    /** Drop the cached WebView for one module (or all) — call after the
     *  module's files change, so the next call reloads the new JS. */
    fun invalidate(moduleId: String? = null) {
        val ids = if (moduleId == null) sessions.keys.toList() else listOf(moduleId)
        for (id in ids) {
            val s = sessions.remove(id) ?: continue
            try { s.webView.destroy() } catch (_: Throwable) { }
            try { s.server.stop() } catch (_: Throwable) { }
        }
    }

    /** The JS side calls this when a handler settles. */
    inner class ToolHost {
        @JavascriptInterface
        fun reply(callId: String, ok: Boolean, text: String) {
            pending.remove(callId)?.complete(ok to text)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun session(moduleId: String): Session? = withContext(Dispatchers.Main) {
        sessions[moduleId]?.let { return@withContext it }
        val module = moduleRegistry.find(moduleId) ?: return@withContext null

        val server = LocalWebServer(moduleRegistry.rootDir(), injectDiagnostics = false)
        server.start()
        val url = "http://127.0.0.1:${server.listeningPort}/$moduleId/${module.manifest.entry}"

        val webView = WebView(appContext)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.allowFileAccess = false
        webView.settings.allowContentAccess = false
        webView.settings.cacheMode = WebSettings.LOAD_NO_CACHE
        webView.addJavascriptInterface(ToolHost(), "__HarnessToolHost")

        val s = Session(moduleId, webView, server)
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, loadedUrl: String?) { s.ready = true }
        }
        webView.loadUrl(url)
        sessions[moduleId] = s
        s
    }

    private suspend fun awaitReady(s: Session, timeoutMs: Long): Boolean {
        val started = System.currentTimeMillis()
        while (!s.ready) {
            if (System.currentTimeMillis() - started > timeoutMs) return false
            delay(100)
        }
        return true
    }

    suspend fun invoke(
        moduleId: String,
        handlerName: String,
        argsJson: String,
        timeoutMs: Long = 30_000,
    ): Result<String> {
        val s = session(moduleId)
            ?: return Result.failure(IllegalStateException("module '$moduleId' is not installed"))
        if (!awaitReady(s, 10_000)) {
            return Result.failure(IllegalStateException("module '$moduleId' did not finish loading"))
        }

        val callId = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<Pair<Boolean, String>>()
        pending[callId] = deferred
        val js = buildInvokeJs(callId, handlerName, argsJson)

        handler.post {
            try {
                s.webView.evaluateJavascript(js, null)
            } catch (t: Throwable) {
                pending.remove(callId)?.complete(false to (t.message ?: "evaluateJavascript failed"))
            }
        }

        return try {
            val (ok, text) = withTimeout(timeoutMs) { deferred.await() }
            if (ok) Result.success(text) else Result.failure(IllegalStateException(text))
        } catch (t: Throwable) {
            Result.failure(
                IllegalStateException(
                    "no reply from module '$moduleId' within ${timeoutMs} ms " +
                        "(does its page define window.__harnessTools.$handlerName?)"
                )
            )
        } finally {
            pending.remove(callId)
        }
    }

    private fun buildInvokeJs(callId: String, handlerName: String, argsJson: String): String {
        val id = jsonString(callId)
        val h = jsonString(handlerName)
        val a = jsonString(argsJson)
        return "(function(){" +
            "var host=window.__HarnessToolHost;" +
            "function reply(ok,text){try{host.reply($id,ok,String(text==null?'':text));}catch(e){}}" +
            "try{" +
            "var t=window.__harnessTools&&window.__harnessTools[$h];" +
            "if(typeof t!=='function'){reply(false,'module does not define window.__harnessTools.$handlerName');return;}" +
            "Promise.resolve().then(function(){return t($a);}).then(function(r){" +
            "reply(true,typeof r==='string'?r:JSON.stringify(r));" +
            "}).catch(function(e){reply(false,String(e&&e.message?e.message:e));});" +
            "}catch(e){reply(false,String(e&&e.message?e.message:e));}" +
            "})();void 0;"
    }

    private fun jsonString(s: String): String {
        val sb = StringBuilder(s.length + 2).append('"')
        for (c in s) {
            when (c) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\u2028' -> sb.append("\\u2028")
                '\u2029' -> sb.append("\\u2029")
                else -> if (c.code < 0x20) sb.append("\\u%04x".format(c.code)) else sb.append(c)
            }
        }
        return sb.append('"').toString()
    }
}
