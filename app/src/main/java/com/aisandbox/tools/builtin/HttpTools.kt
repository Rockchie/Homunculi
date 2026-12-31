package com.aisandbox.tools.builtin

import com.aisandbox.security.CredentialStore
import com.aisandbox.tools.Capability
import com.aisandbox.tools.Tool
import com.aisandbox.tools.ToolContext
import com.aisandbox.tools.ToolResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.net.URL
import java.util.concurrent.TimeUnit

/* Native HTTP for the agent.

   Why this exists: a module running in a WebView is subject to CORS, and
   github.com sends no CORS headers at all — which is why the gitor module
   cannot do an OAuth device flow and has to ask for a pasted token. A Kotlin
   HTTP client has no such restriction.

   Credentials: a `credential` name is resolved through CredentialStore and
   injected as a header here. The secret never appears in the tool result, in
   the transcript, or in a log line. Each credential is bound to specific hosts
   so a token cannot be sent anywhere except where it belongs. */

private val sharedClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
}

/* Redirects are followed by hand when a credential is attached, so a redirect
   can never carry the secret to another host. */
private val manualClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
}

private var cachedCredentials: CredentialStore? = null

private fun credentialsFor(ctx: ToolContext): CredentialStore =
    cachedCredentials ?: CredentialStore(ctx.appContext).also { cachedCredentials = it }

private data class CredentialBinding(
    val header: String,
    val prefix: String,
    val hosts: Set<String>,
)

private val credentialBindings: Map<String, CredentialBinding> = mapOf(
    "github" to CredentialBinding("Authorization", "Bearer ", setOf("api.github.com", "github.com")),
)

private fun hostOf(url: String): String? =
    try { URL(url).host } catch (t: Throwable) { null }

private fun schemeOf(url: String): String? =
    try { URL(url).protocol.lowercase() } catch (t: Throwable) { null }

private fun isLoopback(host: String?): Boolean =
    host == "127.0.0.1" || host == "localhost" || host == "::1"

/* https always; plain http only to this device, where the preview and module
   servers live. */
private fun rejectUnsafeUrl(url: String): String? {
    val scheme = schemeOf(url) ?: return "not a valid URL: $url"
    val host = hostOf(url)
    if (scheme == "https") return null
    if (scheme == "http" && isLoopback(host)) return null
    return "only https URLs are allowed (plain http is allowed only for 127.0.0.1)"
}

private fun extraHeaders(args: JsonObject, into: Headers.Builder) {
    val raw = args["headers"]
    if (raw == null) return
    val obj = try { raw.jsonObject } catch (t: Throwable) { return }
    obj.forEach { (key, value) ->
        value.jsonPrimitive.contentOrNull?.let { into.add(key, it) }
    }
}

private fun defaultHeaders(builder: Headers.Builder) {
    if (builder.get("User-Agent") == null) builder.set("User-Agent", "Homunculi/1.1")
    if (builder.get("Accept") == null) {
        builder.set("Accept", "application/json, text/plain;q=0.9, */*;q=0.8")
    }
}

class HttpRequestTool : Tool {
    override val id = "core.http_request"
    override val version = "1.0"
    override val description =
        "Make an HTTP request from Kotlin rather than from a WebView, so there is no CORS and any API is reachable. " +
            "Returns the status code, content type and body text. Set credential to attach a stored secret without " +
            "ever seeing it: the secret is resolved in Kotlin, injected as an auth header, and only ever sent to that " +
            "credential's own hosts. Use core_web_fetch instead when you want a human page as readable text."
    override val capability = Capability.NONE
    override val parametersJson =
        """{"type":"object","properties":{"method":{"type":"string","description":"GET, POST, PUT, PATCH, DELETE or HEAD (default GET)"},"url":{"type":"string","description":"https URL; plain http is accepted only for 127.0.0.1"},"headers":{"type":"object","description":"Extra headers as a JSON object"},"body":{"type":"string","description":"Request body text, for POST/PUT/PATCH"},"credential":{"type":"string","description":"Name of a stored credential, e.g. 'github'"}},"required":["url"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val method = (args["method"]?.jsonPrimitive?.contentOrNull ?: "GET").trim().uppercase()
        val url = args["url"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            ?: return ToolResult.Error("missing url")

        rejectUnsafeUrl(url)?.let { return ToolResult.Error(it) }
        if (method !in setOf("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD")) {
            return ToolResult.Error("unsupported method: $method")
        }

        val credName = args["credential"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        var extra: Pair<String, String>? = null
        if (credName != null) {
            val binding = credentialBindings[credName]
                ?: return ToolResult.Error(
                    "unknown credential '$credName' (known: ${credentialBindings.keys.sorted().joinToString(", ")})"
                )
            val host = hostOf(url)
            if (host == null || host !in binding.hosts) {
                return ToolResult.Error(
                    "credential '$credName' may only be sent to ${binding.hosts.sorted().joinToString(", ")}"
                )
            }
            val secret = credentialsFor(ctx).get(credName)
                ?: return ToolResult.Error("no credential stored under '$credName'")
            extra = binding.header to (binding.prefix + secret)
        }

        val bodyText = args["body"]?.jsonPrimitive?.contentOrNull
        val client = if (extra != null) manualClient else sharedClient

        var currentUrl = url
        var hops = 0
        var response: Response? = null

        try {
            while (hops <= 3) {
                val builder = Headers.Builder()
                extraHeaders(args, builder)
                extra?.let { (name, value) -> builder.set(name, value) }
                defaultHeaders(builder)
                val headers = builder.build()

                val requestBuilder = Request.Builder().url(currentUrl).headers(headers)
                when {
                    method == "GET" || method == "HEAD" -> requestBuilder.method(method, null)
                    bodyText != null -> requestBuilder.method(
                        method,
                        bodyText.toRequestBody(headers.get("Content-Type")?.toMediaTypeOrNull()),
                    )
                    else -> requestBuilder.method(method, "".toRequestBody(null))
                }

                val r = withContext(Dispatchers.IO) { client.newCall(requestBuilder.build()).execute() }
                val location = r.header("Location")
                if (r.isRedirect && location != null) {
                    val next = URL(URL(currentUrl), location).toString()
                    val fromHost = hostOf(currentUrl)
                    val toHost = hostOf(next)
                    r.close()
                    if (extra != null && toHost != fromHost) {
                        return ToolResult.Error(
                            "refused a redirect to ${toHost ?: "?"}: a credentialed request stays on $fromHost"
                        )
                    }
                    currentUrl = next
                    hops++
                    continue
                }
                response = r
                break
            }
        } catch (t: Throwable) {
            return ToolResult.Error("request failed: ${t.message}")
        }

        val r = response ?: return ToolResult.Error("no response (too many redirects)")

        return r.use { resp ->
            val status = resp.code
            val contentType = resp.header("Content-Type") ?: ""
            val raw = try {
                withContext(Dispatchers.IO) { resp.body?.string() ?: "" }
            } catch (t: Throwable) {
                return ToolResult.Error("could not read the response body: ${t.message}")
            }

            val limit = 80000
            val truncated = raw.length > limit
            val text = if (truncated) raw.take(limit) else raw

            val sb = StringBuilder()
            sb.append("status: ").append(status).append('\n')
            if (contentType.isNotEmpty()) sb.append("content-type: ").append(contentType).append('\n')
            if (truncated) {
                sb.append("truncated: showing ").append(limit).append(" of ").append(raw.length)
                    .append(" chars\n")
            }
            sb.append("url: ").append(currentUrl).append('\n')
            sb.append('\n').append(text)

            ToolResult.Success(
                content = sb.toString(),
                metadata = mapOf("status" to status.toString(), "truncated" to truncated.toString()),
            )
        }
    }
}

class WebFetchTool : Tool {
    override val id = "core.web_fetch"
    override val version = "1.0"
    override val description =
        "Fetch a web page and return its readable text with the HTML stripped. Good for documentation and " +
            "articles. Use core_http_request when you need the raw body, a specific HTTP method, or a credential."
    override val capability = Capability.NONE
    override val parametersJson =
        """{"type":"object","properties":{"url":{"type":"string"},"max_chars":{"type":"integer","description":"Cap the returned text (default 20000, max 120000)"}},"required":["url"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val url = args["url"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            ?: return ToolResult.Error("missing url")
        rejectUnsafeUrl(url)?.let { return ToolResult.Error(it) }

        val maxChars = (args["max_chars"]?.jsonPrimitive?.intOrNull ?: 20000).coerceIn(500, 120000)

        val headers = Headers.Builder()
            .set("User-Agent", "Mozilla/5.0 (Linux; Android) Homunculi/1.1")
            .set("Accept", "text/html,application/xhtml+xml,text/plain;q=0.9,*/*;q=0.8")
            .build()

        val request = Request.Builder().url(url).headers(headers).get().build()

        return try {
            val resp = withContext(Dispatchers.IO) { sharedClient.newCall(request).execute() }
            resp.use {
                if (it.code >= 400) {
                    return ToolResult.Error("HTTP ${it.code} from $url")
                }
                val body = withContext(Dispatchers.IO) { it.body?.string() ?: "" }
                val contentType = it.header("Content-Type") ?: ""
                val text = if (contentType.contains("html", ignoreCase = true)) htmlToText(body) else body.trim()
                val truncated = text.length > maxChars
                ToolResult.Success(
                    content = if (truncated) text.take(maxChars) else text,
                    metadata = mapOf(
                        "url" to url,
                        "chars" to text.length.toString(),
                        "truncated" to truncated.toString(),
                    ),
                )
            }
        } catch (t: Throwable) {
            ToolResult.Error("fetch failed: ${t.message}")
        }
    }
}

private fun htmlToText(html: String): String {
    var s = html
    s = s.replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
    s = s.replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
    s = s.replace(Regex("(?is)<noscript[^>]*>.*?</noscript>"), " ")
    s = s.replace(Regex("(?is)<!--.*?-->"), " ")
    s = s.replace(Regex("(?i)<(br|/p|/div|/li|/h[1-6]|/tr|/section|/article)[^>]*>"), "\n")
    s = s.replace(Regex("<[^>]+>"), " ")
    s = s.replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace("&amp;", "&")
    s = s.replace(Regex("[ \t]+"), " ")
    s = s.replace(Regex("\n[ \t]*"), "\n")
    s = s.replace(Regex("\n{3,}"), "\n\n")
    return s.lines().joinToString("\n") { it.trim() }.trim()
}
