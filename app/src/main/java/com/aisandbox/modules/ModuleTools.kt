package com.aisandbox.tools.builtin

import com.aisandbox.tools.Capability
import com.aisandbox.tools.Tool
import com.aisandbox.tools.ToolContext
import com.aisandbox.tools.ToolResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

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

class InstallModuleTool : Tool {
    override val id = "core.install_module"
    override val version = "1.0"
    override val description = "Validate and install a module by id. Requires manifest.json and the declared entry file to exist. On success the module appears in the Modules tab."
    override val capability = Capability.MODULE_WRITE
    override val parametersJson = """{"type":"object","properties":{"id":{"type":"string"}},"required":["id"]}"""

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val id = args.str("id") ?: return ToolResult.Error("missing id")
        return ctx.moduleRegistry.installModule(id).fold(
            onSuccess = { m ->
                ToolResult.Success(
                    "installed '${m.name}' (id=${m.id}, v${m.version}). Permissions: ${
                        m.permissions.ifEmpty { listOf("(none)") }.joinToString(", ")
                    }. The user can open it from the Modules tab."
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
