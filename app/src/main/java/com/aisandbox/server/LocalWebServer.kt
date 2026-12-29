package com.aisandbox.server

import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder

class LocalWebServer(
    private val rootDir: File,
    port: Int = 0,
    private val injectDiagnostics: Boolean = true,
) : NanoHTTPD("127.0.0.1", port) {

    fun urlFor(path: String = "/"): String =
        "http://127.0.0.1:${listeningPort}$path"

    override fun serve(session: IHTTPSession): Response {
        return try {
            handleServe(session)
        } catch (t: Throwable) {
            newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found: ${session.uri}")
        }
    }

    private fun handleServe(session: IHTTPSession): Response {
        val rawPath = URLDecoder.decode(session.uri, "UTF-8").trimStart('/')
        val target = File(rootDir, rawPath).canonicalFile
        if (!target.path.startsWith(rootDir.canonicalPath)) {
            return newFixedLengthResponse(Response.Status.FORBIDDEN, MIME_PLAINTEXT, "Forbidden")
        }
        if (target.isDirectory) {
            val index = File(target, "index.html")
            if (index.exists() && index.isFile) return serveFile(index)
            return serveDirectory(target, rawPath)
        }
        if (!target.exists() || !target.isFile) {
            return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found: $rawPath")
        }
        return serveFile(target)
    }

    private fun serveFile(file: File): Response {
        return try {
            val ext = file.extension.lowercase()
            if (ext == "html" || ext == "htm") {
                val html = file.readText(Charsets.UTF_8)
                newFixedLengthResponse(
                    Response.Status.OK,
                    "text/html; charset=utf-8",
                    if (injectDiagnostics) injectDiagnostics(html) else html,
                )
            } else {
                newChunkedResponse(Response.Status.OK, mimeTypeFor(file.name), file.inputStream())
            }
        } catch (t: Throwable) {
            newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found: ${file.name}")
        }
    }

    private fun serveDirectory(dir: File, rawPath: String): Response {
        val entries = dir.listFiles()?.sortedWith(
            compareBy({ !it.isDirectory }, { it.name.lowercase() })
        ) ?: emptyList()
        val title = if (rawPath.isEmpty()) "/" else "/$rawPath/"
        val sb = StringBuilder()
        sb.append("<!DOCTYPE html><html><head><meta charset=\"utf-8\">")
        sb.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
        sb.append("<title>").append(title).append("</title>")
        sb.append("<style>")
        sb.append("body{margin:0;padding:16px;background:#111;color:#eee;font-family:system-ui,sans-serif;}")
        sb.append("a{color:#9aa7ff;text-decoration:none;display:block;padding:10px 0;border-bottom:1px solid #222;}")
        sb.append("h1{font-size:15px;margin:0 0 12px 0;color:#aaa;font-weight:500;}")
        sb.append("small{color:#666;}")
        sb.append("</style></head><body>")
        sb.append("<h1>Index of ").append(title).append("</h1>")
        val base = if (rawPath.isEmpty()) "" else "$rawPath/"
        if (rawPath.isNotEmpty()) {
            val parent = rawPath.substringBeforeLast('/', "")
            val parentLink = if (parent.isEmpty()) "/" else "/$parent/"
            sb.append("<a href=\"").append(encodePath(parentLink)).append("\">../</a>")
        }
        entries.forEach { entry ->
            val name = entry.name + if (entry.isDirectory) "/" else ""
            val href = "/" + encodePath(base + name)
            sb.append("<a href=\"").append(href).append("\">")
            sb.append(if (entry.isDirectory) "📁 " else "📄 ")
            sb.append(name.replace("<", "&lt;").replace(">", "&gt;"))
            sb.append("</a>")
        }
        if (entries.isEmpty()) sb.append("<small>Empty folder</small>")
        sb.append("</body></html>")
        return newFixedLengthResponse(
            Response.Status.OK,
            "text/html; charset=utf-8",
            if (injectDiagnostics) injectDiagnostics(sb.toString()) else sb.toString(),
        )
    }

    private fun encodePath(path: String): String =
        path.split('/').joinToString("/") { seg ->
            URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
        }

    private fun injectDiagnostics(html: String): String {
        val script = DIAGNOSTIC_SCRIPT
        val headRegex = Regex("<head[^>]*>", RegexOption.IGNORE_CASE)
        val match = headRegex.find(html)
        return if (match != null) {
            val insertAt = match.range.last + 1
            html.substring(0, insertAt) + script + html.substring(insertAt)
        } else {
            script + html
        }
    }

    private fun mimeTypeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "html", "htm" -> "text/html"
        "js", "mjs" -> "application/javascript"
        "css" -> "text/css"
        "json" -> "application/json"
        "wasm" -> "application/wasm"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "svg" -> "image/svg+xml"
        "glb" -> "model/gltf-binary"
        "gltf" -> "model/gltf+json"
        "mp3" -> "audio/mpeg"
        "ogg" -> "audio/ogg"
        "wav" -> "audio/wav"
        "mp4" -> "video/mp4"
        "ico" -> "image/x-icon"
        else -> "application/octet-stream"
    }

    companion object {
        private val DIAGNOSTIC_SCRIPT = """
<script>
(function(){
  if (window.__aiSandboxPatched) return;
  window.__aiSandboxPatched = true;
  function send(lvl, msg){
    try {
      var b = window.AiSandboxBridge;
      if (b && b[lvl]) b[lvl](String(msg));
    } catch(e){}
  }
  function fmt(args){
    return Array.prototype.map.call(args, function(x){
      try { return typeof x === 'object' ? JSON.stringify(x) : String(x); }
      catch(e){ return String(x); }
    }).join(' ');
  }
  var oL=console.log,oW=console.warn,oE=console.error,oI=console.info,oD=console.debug;
  console.log=function(){send('log',fmt(arguments));oL.apply(console,arguments)};
  console.warn=function(){send('warn',fmt(arguments));oW.apply(console,arguments)};
  console.error=function(){send('error',fmt(arguments));oE.apply(console,arguments)};
  console.info=function(){send('log',fmt(arguments));oI.apply(console,arguments)};
  console.debug=function(){send('log',fmt(arguments));oD.apply(console,arguments)};

  window.addEventListener('error', function(e){
    try {
      if (e && e.target && e.target !== window) {
        send('error','[res-error] ' + (e.target.src || e.target.href || e.target.tagName || 'resource') + ' failed');
      } else {
        send('error','Uncaught: ' + (e.message || e.error || 'error') + ' @ ' + (e.filename || '') + ':' + (e.lineno || 0));
      }
    } catch(err){}
  }, true);

  window.addEventListener('unhandledrejection', function(e){
    try {
      var r = e.reason;
      send('error','Unhandled rejection: ' + (r && r.message ? r.message : String(r)));
    } catch(err){}
  });

  function reportEnv(){
    try {
      var w = window.innerWidth, h = window.innerHeight, dpr = window.devicePixelRatio || 1;
      send('log','[env] inner=' + w + 'x' + h + ' dpr=' + dpr);
      var c = document.createElement('canvas');
      var gl = c.getContext('webgl2') || c.getContext('webgl') || c.getContext('experimental-webgl');
      send('log','[webgl] ' + (gl ? ('OK ' + (gl.getParameter(gl.VERSION) || '')) : 'FAIL'));
    } catch(err){
      send('error','[env] exception: ' + err);
    }
  }
  reportEnv();
  document.addEventListener('DOMContentLoaded', function(){
    send('log','[ready] DOMContentLoaded');
    reportEnv();
  });
  window.addEventListener('load', function(){
    send('log','[ready] load');
    setTimeout(function(){
      try { window.dispatchEvent(new Event('resize')); } catch(e){}
      reportEnv();
    }, 200);
  });
})();
</script>
""".trimIndent()
    }
}
