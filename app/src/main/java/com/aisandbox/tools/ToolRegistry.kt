package com.aisandbox.tools

import com.aisandbox.agent.ToolSchema

class ToolRegistry {
    private val tools = LinkedHashMap<String, Tool>()

    fun register(tool: Tool) {
        require(tool.id.contains('.')) { "Tool id must be namespaced: ${tool.id}" }
        tools[tool.id] = tool
    }

    fun unregister(id: String) { tools.remove(id) }
    fun byId(id: String): Tool? = tools[id]
    fun all(): List<Tool> = tools.values.toList()

    fun visibleTo(capabilities: Set<String>): List<Tool> =
        tools.values.filter { it.capability == Capability.NONE || it.capability in capabilities }

    fun schemasFor(capabilities: Set<String>): List<ToolSchema> =
        visibleTo(capabilities).map { it.toSchema() }
}
