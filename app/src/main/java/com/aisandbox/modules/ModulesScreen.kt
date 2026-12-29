package com.aisandbox.ui.modules

import android.annotation.SuppressLint
import android.graphics.Color
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.aisandbox.di.AppContainer
import com.aisandbox.modules.InstalledModule
import com.aisandbox.modules.ModuleBridge
import com.aisandbox.server.LocalWebServer
import design.forge.forgeColors

@Composable
fun ModulesScreen(container: AppContainer) {
    val c = forgeColors
    val modules by container.moduleRegistry.modules.collectAsState()
    var openModule by remember { mutableStateOf<InstalledModule?>(null) }

    val active = openModule
    if (active != null) {
        ModuleHostScreen(
            module = active,
            container = container,
            onBack = { openModule = null },
        )
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.surfacePage)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Modules",
                style = MaterialTheme.typography.title,
                color = c.text,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
            IconButton(onClick = { container.moduleRegistry.refresh() }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = c.textMuted)
            }
        }
        HorizontalDivider(color = c.border)

        if (modules.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp),
                ) {
                    Text("No modules installed", style = MaterialTheme.typography.title, color = c.text)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Ask the agent to build one — it appears here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textMuted,
                    )
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(modules, key = { it.manifest.id }) { m ->
                    Surface(
                        onClick = { openModule = m },
                        shape = RoundedCornerShape(20.dp),
                        color = c.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(46.dp)
                                    .background(c.surfaceSunken, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Extension, contentDescription = null, tint = c.textMuted)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    m.manifest.name,
                                    style = MaterialTheme.typography.title,
                                    color = c.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${m.manifest.id} · v${m.manifest.version}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (m.manifest.description.isNotBlank()) {
                                    Text(
                                        m.manifest.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.textMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = c.textMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModuleHostScreen(
    module: InstalledModule,
    container: AppContainer,
    onBack: () -> Unit,
) {
    val c = forgeColors
    var server by remember(module.manifest.id) { mutableStateOf<LocalWebServer?>(null) }
    var serverPort by remember(module.manifest.id) { mutableIntStateOf(0) }

    DisposableEffect(module.manifest.id) {
        val srv = LocalWebServer(container.moduleRegistry.rootDir(), injectDiagnostics = false)
        srv.start()
        server = srv
        serverPort = srv.listeningPort
        onDispose {
            try { srv.stop() } catch (_: Throwable) { }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.surfacePage)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = c.text)
            }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(
                    module.manifest.name,
                    style = MaterialTheme.typography.title,
                    color = c.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "v${module.manifest.version}",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted,
                )
            }
        }
        HorizontalDivider(color = c.border)
        if (serverPort == 0) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = c.text)
            }
        } else {
            ModuleWebView(
                url = "http://127.0.0.1:$serverPort/${module.manifest.id}/${module.manifest.entry}",
                module = module,
                container = container,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ModuleWebView(
    url: String,
    module: InstalledModule,
    container: AppContainer,
    modifier: Modifier = Modifier,
) {
    val webViewRef = remember { arrayOfNulls<WebView>(1) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(Color.BLACK)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.cacheMode = WebSettings.LOAD_NO_CACHE
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true

                val bridge = ModuleBridge(
                    moduleId = module.manifest.id,
                    permissions = module.manifest.permissions.toSet(),
                    storage = container.moduleStorage,
                    agentProxy = container.moduleAgentProxy,
                    context = ctx,
                    mainHandler = mainHandler,
                    webViewProvider = { webViewRef[0] },
                )
                addJavascriptInterface(bridge, "Harness")

                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                        Log.d(
                            "Module/${module.manifest.id}",
                            "[${msg.messageLevel()}] ${msg.message()} (${msg.sourceId()}:${msg.lineNumber()})"
                        )
                        return true
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun onReceivedError(
                        view: WebView?,
                        request: android.webkit.WebResourceRequest?,
                        error: android.webkit.WebResourceError?,
                    ) {
                        Log.e(
                            "Module/${module.manifest.id}",
                            "load error ${request?.url}: ${error?.description}"
                        )
                    }
                }
                webViewRef[0] = this
                loadUrl(url)
            }
        },
        update = { webViewRef[0] = it },
    )
}
