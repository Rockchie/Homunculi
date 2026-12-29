package com.aisandbox.tools.builtin

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.aisandbox.server.LocalWebServer
import com.aisandbox.tools.Capability
import com.aisandbox.tools.Tool
import com.aisandbox.tools.ToolContext
import com.aisandbox.tools.ToolResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.coroutines.resume

private fun JsonObject.str(name: String): String? =
    this[name]?.jsonPrimitive?.contentOrNull

class CreateModuleTool : Tool {
    override val id = "core.create_module"
    override val version = "1.0"
    override val description = "Create a new module folder in app-private storage. id must match ^[a-z][a-z0-9_-]{1,40}$ (lowercase, starts with a letter). After creating the folder, write manifest.json, interface.html, main.js, etc. with core.write_module_file, then call core.install_module."
    override val capability = Capability.MODULE_WRITE
    override val parametersJson = """{"type":"object","properties":{"id":{"type":"string","description":"Module id (lowercase, e.g. 'hello', 'notes', 'timer')"}},"required":["id"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val id = args.str("id") ?: return ToolResult.Error("missing id")
        return ctx.moduleRegistry.createModule(id).fold(
            onSuccess = { dir -> ToolResult.Success("created module folder '${dir.name}'. Next: core.write_module_file for manifest.json, interface.html, main.js; then core.install_module.") },
            onFailure = { ToolResult.Error("create module failed: ${it.message}") },
        )
    }
}

class WriteModuleFileTool : Tool {
    override val id = "core.write_module_file"
    override val version = "1.0"
    override val description = "Write a UTF-8 text file inside a module folder. Relative paths only (e.g. manifest.json, interface.html, main.js, assets/style.css). Creates parent directories."
    override val capability = Capability.MODULE_WRITE
    override val parametersJson = """{"type":"object","properties":{"id":{"type":"string"},"path":{"type":"string"},"content":{"type":"string"}},"required":["id","path","content"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val id = args.str("id") ?: return ToolResult.Error("missing id")
        val path = args.str("path") ?: return ToolResult.Error("missing path")
        val content = args.str("content") ?: return ToolResult.Error("missing content")
        return ctx.moduleRegistry.writeModuleFile(id, path, content).fold(
            onSuccess = { ToolResult.Success("wrote ${content.length} chars to module $id/$path") },
            onFailure = { ToolResult.Error("write failed: ${it.message}") },
        )
    }
}

class ReadModuleFileTool : Tool {
    override val id = "core.read_module_file"
    override val version = "1.0"
    override val description = "Read a text file inside a module folder. Use this to inspect what was written, check for empty files, or debug why a module failed to load."
    override val capability = Capability.MODULE_READ
    override val parametersJson = """{"type":"object","properties":{"id":{"type":"string"},"path":{"type":"string"}},"required":["id","path"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val id = args.str("id") ?: return ToolResult.Error("missing id")
        val path = args.str("path") ?: return ToolResult.Error("missing path")
        return ctx.moduleRegistry.readModuleFile(id, path).fold(
            onSuccess = { ToolResult.Success(it.ifBlank { "(file is empty)" }) },
            onFailure = { ToolResult.Error("read failed: ${it.message}") },
        )
    }
}

class ListModuleFilesTool : Tool {
    override val id = "core.list_module_files"
    override val version = "1.0"
    override val description = "List every file in a module folder with byte sizes. Use to verify the module's files are present and non-empty."
    override val capability = Capability.MODULE_READ
    override val parametersJson = """{"type":"object","properties":{"id":{"type":"string"}},"required":["id"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val id = args.str("id") ?: return ToolResult.Error("missing id")
        return ctx.moduleRegistry.listModuleFiles(id).fold(
            onSuccess = { ToolResult.Success(it.joinToString("\n").ifEmpty { "(empty module)" }) },
            onFailure = { ToolResult.Error("list failed: ${it.message}") },
        )
    }
}

class InstallModuleTool : Tool {
    override val id = "core.install_module"
    override val version = "1.0"
    override val description = "Validate and install a module by id. Requires manifest.json and a non-empty entry file to exist. On success the module appears in the Modules tab."
    override val capability = Capability.MODULE_WRITE
    override val parametersJson = """{"type":"object","properties":{"id":{"type":"string"}},"required":["id"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val id = args.str("id") ?: return ToolResult.Error("missing id")
        return ctx.moduleRegistry.installModule(id).fold(
            onSuccess = { m ->
                ToolResult.Success(
                    "installed '${m.name}' (id=${m.id}, v${m.version}). Permissions: ${
                        m.permissions.ifEmpty { listOf("(none)") }.joinToString(", ")
                    }. The user can open it from the Modules tab. Call core_test_module('$id') to verify it loads without JS errors before asking the user to open it."
                )
            },
            onFailure = { ToolResult.Error("install failed: ${it.message}") },
        )
    }
}

class ListModulesTool : Tool {
    override val id = "core.list_modules"
    override val version = "1.0"
    override val description = "List installed modules with their ids, versions, and permissions."
    override val capability = Capability.MODULE_READ
    override val parametersJson = """{"type":"object","properties":{}}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val mods = ctx.moduleRegistry.modules.value
        if (mods.isEmpty()) return ToolResult.Success("(no modules installed)")
        val text = mods.joinToString("\n") { m ->
            "- ${m.manifest.id}: ${m.manifest.name} v${m.manifest.version} [${m.manifest.permissions.joinToString(",")}]"
        }
        return ToolResult.Success(text)
    }
}

class UninstallModuleTool : Tool {
    override val id = "core.uninstall_module"
    override val version = "1.0"
    override val description = "Delete a module folder completely. Use to clean up before rebuilding a module from scratch."
    override val capability = Capability.MODULE_WRITE
    override val parametersJson = """{"type":"object","properties":{"id":{"type":"string"}},"required":["id"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val id = args.str("id") ?: return ToolResult.Error("missing id")
        return ctx.moduleRegistry.uninstall(id).fold(
            onSuccess = { ToolResult.Success("uninstalled '$id'") },
            onFailure = { ToolResult.Error("uninstall failed: ${it.message}") },
        )
    }
}

class GetModuleLogsTool : Tool {
    override val id = "core.get_module_logs"
    override val version = "1.0"
    override val description = "Read the last N console/error/log lines a module has produced. Use after the user opens a module and reports issues, or after core.test_module to see runtime behavior. Includes console.log/error/warn, network load errors, and Harness.log calls."
    override val capability = Capability.MODULE_READ
    override val parametersJson = """{"type":"object","properties":{"id":{"type":"string"},"tail":{"type":"integer","description":"How many trailing lines to return (default 100, max 300)"},"clear":{"type":"boolean","description":"Clear the log buffer after reading"}},"required":["id"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val id = args.str("id") ?: return ToolResult.Error("missing id")
        val tail = (args["tail"]?.jsonPrimitive?.intOrNull ?: 100).coerceIn(1, 300)
        val clear = args["clear"]?.jsonPrimitive?.contentOrNull?.toBoolean() ?: false
        val logs = ctx.moduleLogStore.get(id)
        if (clear) ctx.moduleLogStore.clear(id)
        if (logs.isEmpty()) {
            return ToolResult.Success("(no logs for module '$id' — either it hasn't been opened yet, or it loaded but logged nothing)")
        }
        val slice = logs.takeLast(tail)
        return ToolResult.Success(
            "(showing ${slice.size} of ${logs.size} log lines)\n" + slice.joinToString("\n"),
            mapOf("count" to slice.size.toString()),
        )
    }
}

class TestModuleTool : Tool {
    override val id = "core.test_module"
    override val version = "1.0"
    override val description = "Load a module's entry HTML in a headless WebView for wait_ms and return all console/error output. Use this to verify a module loads without JS errors BEFORE asking the user to open it. The module must be installed first (core_install_module). Each call spins up a fresh WebView — the module's storage persists but session state doesn't."
    override val capability = Capability.MODULE_READ
    override val parametersJson = """{"type":"object","properties":{"id":{"type":"string"},"wait_ms":{"type":"integer","description":"How long to wait for the page to load and log (default 2500, max 8000)"}},"required":["id"]}"""

    @SuppressLint("SetJavaScriptEnabled")
    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val id = args.str("id") ?: return ToolResult.Error("missing id")
        val waitMs = (args["wait_ms"]?.jsonPrimitive?.intOrNull ?: 2500).coerceIn(500, 8000)
        val module = ctx.moduleRegistry.find(id)
            ?: return ToolResult.Error("module '$id' not installed — call core_install_module first")

        val logs = mutableListOf<String>()
        val appContext = ctx.appContext

        return withContext(Dispatchers.Main) {
            val server = LocalWebServer(ctx.moduleRegistry.rootDir(), injectDiagnostics = false)
            server.start()
            try {
                val url = "http://127.0.0.1:${server.listeningPort}/$id/${module.manifest.entry}"
                logs.add("[test] loading $url")
                suspendCancellableCoroutine<Unit> { cont ->
                    val handler = Handler(Looper.getMainLooper())
                    val webView = WebView(appContext)
                    webView.settings.javaScriptEnabled = true
                    webView.settings.domStorageEnabled = true
                    webView.settings.allowFileAccess = false
                    webView.settings.allowContentAccess = false
                    webView.settings.cacheMode = WebSettings.LOAD_NO_CACHE
                    webView.settings.useWideViewPort = true
                    webView.settings.loadWithOverviewMode = true

                    webView.webChromeClient = object : WebChromeClient() {
                        override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                            val level = msg.messageLevel().name.lowercase()
                            logs.add("[$level] ${msg.message()} (${msg.sourceId()}:${msg.lineNumber()})")
                            return true
                        }
                    }
                    webView.webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                            logs.add("[nav] starting $url")
                        }
                        override fun onPageFinished(view: WebView?, url: String?) {
                            logs.add("[nav] loaded $url")
                        }
                        override fun onReceivedError(
                            view: WebView?,
                            request: android.webkit.WebResourceRequest?,
                            error: android.webkit.WebResourceError?,
                        ) {
                            val mainFrame = request?.isForMainFrame == true
                            logs.add("[error${if (mainFrame) " main-frame" else ""}] ${request?.url} → ${error?.description}")
                        }
                    }

                    webView.loadUrl(url)
                    handler.postDelayed({
                        try { webView.destroy() } catch (_: Throwable) { }
                        if (cont.isActive) cont.resume(Unit)
                    }, waitMs.toLong())
                }
            } finally {
                try { server.stop() } catch (_: Throwable) { }
            }
            ToolResult.Success(
                "headless run for $waitMs ms:\n" + logs.joinToString("\n") +
                    if (logs.size <= 1) "\n(no console output — page loaded but logged nothing. Check that interface.html is not blank, and that any <script src> paths resolve.)" else ""
            )
        }
    }
}
