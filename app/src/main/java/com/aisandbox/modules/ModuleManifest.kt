package com.aisandbox.modules

import kotlinx.serialization.Serializable

@Serializable
data class ModuleManifest(
    val manifestVersion: Int = 1,
    val id: String,
    val name: String,
    val version: String = "1.0.0",
    val description: String = "",
    val entry: String = "interface.html",
    val permissions: List<String> = emptyList(),
    val tools: List<ModuleToolDecl> = emptyList(),
)

/* A module can expose JS functions as agent tools. Declared here, registered
   into the tool registry from ModuleRegistry.modules, executed by
   ModuleToolBridge. Requires the "agent.tools" permission. */
@Serializable
data class ModuleToolDecl(
    val name: String,
    val description: String = "",
    val parametersJson: String = """{"type":"object","properties":{}}""",
    val handler: String = "",
)

object ModulePermission {
    const val STORAGE_READ = "storage.read"
    const val STORAGE_WRITE = "storage.write"
    const val AGENT_CHAT = "agent.chat"
    const val UI_TOAST = "ui.toast"
    const val AGENT_TOOLS = "agent.tools"

    val all = setOf(STORAGE_READ, STORAGE_WRITE, AGENT_CHAT, UI_TOAST, AGENT_TOOLS)
}
