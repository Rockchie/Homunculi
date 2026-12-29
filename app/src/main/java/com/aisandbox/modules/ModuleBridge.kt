package com.aisandbox.modules

import android.content.Context
import android.os.Handler
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.Toast

class ModuleBridge(
    private val moduleId: String,
    private val permissions: Set<String>,
    private val storage: ModuleStorage,
    private val agentProxy: ModuleAgentProxy,
    private val logStore: ModuleLogStore,
    private val context: Context,
    private val mainHandler: Handler,
    private val webViewProvider: () -> WebView?,
) {
    @JavascriptInterface
    fun moduleId(): String = moduleId

    @JavascriptInterface
    fun hasPermission(p: String): Boolean = p in permissions

    @JavascriptInterface
    fun log(msg: String) {
        Log.d("Module/$moduleId", msg)
        logStore.append(moduleId, "[bridge] $msg")
    }

    @JavascriptInterface
    fun toast(msg: String): Boolean {
        if (ModulePermission.UI_TOAST !in permissions) return false
        mainHandler.post {
            try {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            } catch (_: Throwable) { }
        }
        return true
    }

    @JavascriptInterface
    fun storageGet(key: String): String? {
        if (ModulePermission.STORAGE_READ !in permissions) return null
        return storage.get(moduleId, key)
    }

    @JavascriptInterface
    fun storageSet(key: String, value: String): Boolean {
        if (ModulePermission.STORAGE_WRITE !in permissions) return false
        storage.set(moduleId, key, value)
        return true
    }

    @JavascriptInterface
    fun agentChat(prompt: String, requestId: String) {
        if (ModulePermission.AGENT_CHAT !in permissions) {
            dispatchReply(requestId, false, "permission 'agent.chat' not granted")
            return
        }
        agentProxy.chat(prompt) { ok, text ->
            dispatchReply(requestId, ok, text)
        }
    }

    private fun dispatchReply(requestId: String, ok: Boolean, text: String) {
        val js = "if (window.onHarnessAgentReply) { window.onHarnessAgentReply(${jsonString(requestId)}, ${if (ok) "true" else "false"}, ${jsonString(text)}); }"
        mainHandler.post {
            try {
                webViewProvider()?.evaluateJavascript(js, null)
            } catch (_: Throwable) { }
        }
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
