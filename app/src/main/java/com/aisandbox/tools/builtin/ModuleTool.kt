package com.aisandbox.tools.builtin

import com.aisandbox.modules.ModuleToolBridge
import com.aisandbox.modules.ModuleToolDecl
import com.aisandbox.tools.Capability
import com.aisandbox.tools.Tool
import com.aisandbox.tools.ToolContext
import com.aisandbox.tools.ToolResult
import kotlinx.serialization.json.JsonObject

/* One tool declared by a module's manifest.

   id is "mod.<moduleId>.<name>" — dotted, because ToolRegistry requires a
   namespaced id. The handler is called in the module's own WebView, so a
   module that wants to be useful writes:

     window.__harnessTools = { runBatch: function (argsJson) { … } }
*/
class ModuleTool(
    private val moduleId: String,
    private val decl: ModuleToolDecl,
    private val bridge: ModuleToolBridge,
) : Tool {
    override val id = "mod.$moduleId.${decl.name}"
    override val version = "1.0"
    override val description =
        if (decl.description.isBlank()) "Module tool '${decl.name}' from module '$moduleId'"
        else decl.description
    override val capability = Capability.MODULE_READ
    override val parametersJson = decl.parametersJson

    override suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult {
        val handlerName = decl.handler.ifBlank { decl.name }
        return bridge.invoke(moduleId, handlerName, args.toString()).fold(
            onSuccess = { ToolResult.Success(it.ifBlank { "(module returned an empty result)" }) },
            onFailure = { ToolResult.Error(it.message ?: "module tool '$id' failed") },
        )
    }
}
