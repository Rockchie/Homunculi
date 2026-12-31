package com.aisandbox.tools

import com.aisandbox.agent.ToolSchema

class ToolRegistry {
    private val tools = LinkedHashMap<String, Tool>()

    /* Modules contribute tools on demand, so installing or uninstalling a
       module is reflected immediately with no bookkeeping: the provider reads
       the module registry each time the tool list is asked for. */
    private var dynamicProvider: () -> List<Tool> = { emptyList() }

    fun setDynamicProvider(provider: () -> List<Tool>) {
        dynamicProvider = provider
    }

    fun register(tool: Tool) {
        require(tool.id.contains('.')) { "Tool id must be namespaced: ${tool.id}" }
        tools[tool.id] = tool
    }

    fun unregister(id: String) { tools.remove(id) }

    /** Registered tools plus whatever the dynamic provider currently offers.
     *  Dynamic entries never shadow a registered tool of the same id. */
    private fun merged(): List<Tool> {
        val out = LinkedHashMap<String, Tool>()
        for ((k, v) in tools) out[k] = v
        for (t in dynamicProvider()) {
            if (!out.containsKey(t.id)) out[t.id] = t
        }
        return out.values.toList()
    }

    fun byId(id: String): Tool? = tools[id] ?: dynamicProvider().firstOrNull { it.id == id }

    fun all(): List<Tool> = merged()

    fun visibleTo(capabilities: Set<String>): List<Tool> =
        merged().filter { it.capability == Capability.NONE || it.capability in capabilities }

    fun schemasFor(capabilities: Set<String>): List<ToolSchema> =
        visibleTo(capabilities).map { it.toSchema() }
}
