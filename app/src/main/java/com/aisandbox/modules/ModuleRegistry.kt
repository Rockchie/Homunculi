package com.aisandbox.modules

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import java.io.File

data class InstalledModule(
    val manifest: ModuleManifest,
    val dir: File,
    val installedAt: Long,
)

class ModuleRegistry(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val _rootDir: File = File(context.filesDir, "modules").apply { mkdirs() }

    private val _modules = MutableStateFlow<List<InstalledModule>>(emptyList())
    val modules: StateFlow<List<InstalledModule>> = _modules

    init { refresh() }

    fun rootDir(): File = _rootDir

    fun moduleDir(id: String): File = File(_rootDir, id)

    fun find(id: String): InstalledModule? = _modules.value.firstOrNull { it.manifest.id == id }

    fun refresh() {
        val list = _rootDir.listFiles()?.mapNotNull { dir ->
            val manifestFile = File(dir, "manifest.json")
            if (!manifestFile.exists()) return@mapNotNull null
            try {
                val manifest = json.decodeFromString<ModuleManifest>(manifestFile.readText())
                InstalledModule(manifest, dir, manifestFile.lastModified())
            } catch (_: Throwable) { null }
        }?.sortedBy { it.manifest.name.lowercase() } ?: emptyList()
        _modules.value = list
    }

    fun createModule(id: String): Result<File> = runCatching {
        validateId(id)
        val dir = moduleDir(id).apply { mkdirs() }
        dir
    }

    fun writeModuleFile(id: String, relativePath: String, content: String): Result<File> = runCatching {
        validateId(id)
        val cleanPath = relativePath.trim().trimStart('/')
        if (cleanPath.isEmpty()) throw IllegalArgumentException("empty path")
        if (cleanPath.contains("..")) throw IllegalArgumentException("path may not contain '..'")
        val root = moduleDir(id).canonicalFile
        root.mkdirs()
        val file = File(root, cleanPath).canonicalFile
        if (!file.path.startsWith(root.path)) throw IllegalArgumentException("path escapes module dir")
        file.parentFile?.mkdirs()
        file.writeText(content)
        file
    }

    fun readModuleFile(id: String, relativePath: String): Result<String> = runCatching {
        validateId(id)
        val cleanPath = relativePath.trim().trimStart('/')
        if (cleanPath.isEmpty()) throw IllegalArgumentException("empty path")
        if (cleanPath.contains("..")) throw IllegalArgumentException("path may not contain '..'")
        val root = moduleDir(id).canonicalFile
        val file = File(root, cleanPath).canonicalFile
        if (!file.path.startsWith(root.path)) throw IllegalArgumentException("path escapes module dir")
        if (!file.exists() || !file.isFile) throw IllegalArgumentException("file not found: $cleanPath")
        if (file.length() > 512 * 1024) throw IllegalArgumentException("file too large to read (${file.length()} bytes)")
        file.readText()
    }

    fun listModuleFiles(id: String): Result<List<String>> = runCatching {
        validateId(id)
        val root = moduleDir(id)
        if (!root.exists()) throw IllegalArgumentException("module not found")
        val out = mutableListOf<String>()
        fun walk(dir: File, prefix: String, depth: Int) {
            if (depth > 4) return
            val children = dir.listFiles()?.sortedBy { it.name.lowercase() } ?: return
            for (c in children) {
                val rel = if (prefix.isEmpty()) c.name else "$prefix/${c.name}"
                if (c.isDirectory) {
                    out += "$rel/"
                    walk(c, rel, depth + 1)
                } else {
                    out += "$rel (${c.length()} bytes)"
                }
            }
        }
        walk(root, "", 0)
        out
    }

    fun installModule(id: String): Result<ModuleManifest> = runCatching {
        validateId(id)
        val dir = moduleDir(id)
        if (!dir.exists() || !dir.isDirectory) throw IllegalArgumentException("module folder '$id' not found")
        val manifestFile = File(dir, "manifest.json")
        if (!manifestFile.exists()) throw IllegalArgumentException("manifest.json is required")
        val manifest = json.decodeFromString<ModuleManifest>(manifestFile.readText())
        if (manifest.id != id) {
            throw IllegalArgumentException("manifest.id '${manifest.id}' must match folder id '$id'")
        }
        if (manifest.manifestVersion != 1) {
            throw IllegalArgumentException("unsupported manifestVersion ${manifest.manifestVersion}")
        }
        if (manifest.name.isBlank()) throw IllegalArgumentException("manifest.name is required")
        if (manifest.entry.isBlank()) throw IllegalArgumentException("manifest.entry is required")
        if (manifest.entry.contains("..") || manifest.entry.startsWith("/")) {
            throw IllegalArgumentException("manifest.entry must be a relative path")
        }
        val entryFile = File(dir, manifest.entry)
        if (!entryFile.exists() || !entryFile.isFile) {
            throw IllegalArgumentException("entry file '${manifest.entry}' not found in module folder")
        }
        if (entryFile.length() == 0L) {
            throw IllegalArgumentException("entry file '${manifest.entry}' is empty — write HTML into it before installing")
        }
        val unknown = manifest.permissions.filter { it !in ModulePermission.all }
        if (unknown.isNotEmpty()) {
            throw IllegalArgumentException("unknown permission(s): ${unknown.joinToString(", ")}. Allowed: ${ModulePermission.all.joinToString(", ")}")
        }
        refresh()
        manifest
    }

    fun uninstall(id: String): Result<Unit> = runCatching {
        val dir = moduleDir(id)
        if (!dir.exists()) throw IllegalArgumentException("module '$id' not installed")
        dir.deleteRecursively()
        refresh()
    }

    private fun validateId(id: String) {
        if (!Regex("^[a-z][a-z0-9_-]{1,40}$").matches(id)) {
            throw IllegalArgumentException("id must match ^[a-z][a-z0-9_-]{1,40}$ (lowercase, starts with a letter, 2-41 chars), got '$id'")
        }
    }
}
