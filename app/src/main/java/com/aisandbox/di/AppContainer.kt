package com.aisandbox.di

import android.app.Application
import android.content.Context
import com.aisandbox.agent.AgentOrchestrator
import com.aisandbox.agent.ProviderFactory
import com.aisandbox.data.ProjectMemoryRepository
import com.aisandbox.data.ProjectRepository
import com.aisandbox.data.ThreadRepository
import com.aisandbox.data.ToolUsageRepository
import com.aisandbox.data.db.AppDatabase
import com.aisandbox.fs.SafBroker
import com.aisandbox.preview.PreviewManager
import com.aisandbox.security.CredentialStore
import com.aisandbox.tools.ToolRegistry
import com.aisandbox.tools.builtin.*

class AppContainer(private val app: Application) {

    val appContext: Context get() = app

    val database: AppDatabase by lazy { AppDatabase.build(app) }
    val safBroker: SafBroker by lazy { SafBroker(app) }
    val credentialStore: CredentialStore by lazy { CredentialStore(app) }
    val providerFactory: ProviderFactory by lazy { ProviderFactory() }
    val previewManager: PreviewManager by lazy { PreviewManager(app, safBroker) }

    val projectRepo by lazy { ProjectRepository(database) }
    val threadRepo by lazy { ThreadRepository(database) }
    val memoryRepo by lazy { ProjectMemoryRepository(database) }
    val usageRepo by lazy { ToolUsageRepository(database) }

    val toolRegistry: ToolRegistry by lazy {
        ToolRegistry().apply {
            register(ListFilesTool())
            register(ReadFileTool())
            register(WriteFileTool())
            register(AppendFileTool())
            register(EditFileTool())
            register(CreateDirectoryTool())
            register(DeleteFileTool())
            register(SearchFilesTool())
            register(UnzipTool())
            register(FinishTaskTool())
            register(SpawnWorkerTool())
            register(RememberTool())
            register(RunPreviewTool())
            register(SetPreviewEntryTool())
            register(StopPreviewTool())
            register(RefreshPreviewTool())
            register(GetConsoleLogsTool())
        }
    }

    val orchestrator: AgentOrchestrator by lazy {
        AgentOrchestrator(
            db = database, tools = toolRegistry, providerFactory = providerFactory,
            credentials = credentialStore, safBroker = safBroker,
            memoryRepo = memoryRepo, usageRepo = usageRepo,
            previewManager = previewManager,
        )
    }
}
