package com.aisandbox.server

import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.net.URLDecoder

class LocalWebServer(
    private val rootDir: File,
    port: Int = 0,
) : NanoHTTPD("127.0.0.1", port) {

    fun urlFor(path: String = "/"): String =
        "http://127.0.0.1:${listeningPort}$path"

    override fun serve(session: IHTTPSession): Response {
        val rawPath = URLDecoder.decode(session.uri, "UTF-8").trimStart('/')
        val target = File(rootDir, rawPath).canonicalFile
        if (!target.path.startsWith(rootDir.canonicalPath)) {
            return newFixedLengthResponse(Response.Status.FORBIDDEN, MIME_PLAINTEXT, "Forbidden")
        }
        val file = if (target.isDirectory) File(target, "index.html") else target
        if (!file.exists() || !file.isFile) {
            return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "Not found: $rawPath")
        }
        return newChunkedResponse(Response.Status.OK, mimeTypeFor(file.name), file.inputStream())
    }

    private fun mimeTypeFor(name: String): String = when (name.substringAfterLast('.', "")) {
        "html", "htm" -> "text/html"
        "js", "mjs" -> "application/javascript"
        "css" -> "text/css"
        "json" -> "application/json"
        "wasm" -> "application/wasm"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "svg" -> "image/svg+xml"
        "glb" -> "model/gltf-binary"
        "gltf" -> "model/gltf+json"
        else -> "application/octet-stream"
    }
}
