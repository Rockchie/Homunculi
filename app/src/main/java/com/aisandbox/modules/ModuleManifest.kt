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
)

object ModulePermission {
    const val STORAGE_READ = "storage.read"
    const val STORAGE_WRITE = "storage.write"
    const val AGENT_CHAT = "agent.chat"
    const val UI_TOAST = "ui.toast"

    val all = setOf(STORAGE_READ, STORAGE_WRITE, AGENT_CHAT, UI_TOAST)
}
