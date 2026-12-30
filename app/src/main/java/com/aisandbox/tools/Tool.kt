package com.aisandbox.tools

import android.content.Context
import android.net.Uri
import com.aisandbox.agent.ToolSchema
import com.aisandbox.data.ProjectMemoryRepository
import com.aisandbox.data.db.AppDatabase
import com.aisandbox.fs.SafBroker
import com.aisandbox.modules.ModuleLogStore
import com.aisandbox.modules.ModuleRegistry
import com.aisandbox.preview.PreviewManager
import kotlinx.serialization.json.JsonObject

object Capability {
    const val FILES_READ = "project.files.read"
    const val FILES_WRITE = "project.files.write"
    const val FILES_DELETE = "project.files.delete"
    const val PREVIEW_CONTROL = "preview.control"
    const val PREVIEW_READ = "preview.read"
    const val PREFERENCES_WRITE = "preferences.write"
    const val MODULE_READ = "module.read"
    const val MODULE_WRITE = "module.write"
    const val NONE = "core.none"
}

interface Tool {
    val id: String
    val version: String
    val description: String
    val capability: String
    val parametersJson: String
    val approvalRequired: Boolean get() = false

    suspend fun execute(args: JsonObject, ctx: ToolContext): ToolResult

    fun toSchema() = ToolSchema(
        name = id,
        description = "$description [v$version | capability=$capability]",
        parametersJson = parametersJson,
    )
}

data class ToolContext(
    val taskId: String,
    val threadId: String,
    val projectId: String,
    val agentId: String,
    val folderUri: Uri?,
    val grantedCapabilities: Set<String>,
    val safBroker: SafBroker,
    val db: AppDatabase,
    val memory: ProjectMemoryRepository,
    val previewManager: PreviewManager,
    val moduleRegistry: ModuleRegistry,
    val moduleLogStore: ModuleLogStore,
    val appContext: Context,
    val runWorker: suspend (workerThreadId: String) -> Unit = {},
)

sealed interface ToolResult {
    val isSuccess: Boolean

    data class Success(val content: String, val metadata: Map<String, String> = emptyMap()) : ToolResult {
        override val isSuccess = true
    }
    data class Error(val message: String, val retryable: Boolean = false) : ToolResult {
        override val isSuccess = false
    }
    data class NeedsApproval(val reason: String) : ToolResult {
        override val isSuccess = false
    }
}

fun ToolResult.asText(): String = when (this) {
    is ToolResult.Success -> content
    is ToolResult.Error -> "ERROR: $message"
    is ToolResult.NeedsApproval -> "NEEDS_APPROVAL: $reason"
}
