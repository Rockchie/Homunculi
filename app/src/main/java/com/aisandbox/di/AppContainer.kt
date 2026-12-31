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
import com.aisandbox.modules.ModuleAgentProxy
import com.aisandbox.modules.ModuleLogStore
import com.aisandbox.modules.ModulePermission
import com.aisandbox.modules.ModuleRegistry
import com.aisandbox.modules.ModuleStorage
import com.aisandbox.modules.ModuleToolBridge
import com.aisandbox.preview.PreviewManager
import com.aisandbox.security.CredentialStore
import com.aisandbox.skills.ListSkillsTool
import com.aisandbox.skills.LoadSkillTool
import com.aisandbox.skills.SkillRegistry
import com.aisandbox.skills.WriteSkillTool
import com.aisandbox.tools.ToolRegistry
import com.aisandbox.tools.builtin.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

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

    val moduleRegistry: ModuleRegistry by lazy { ModuleRegistry(app) }
    val moduleStorage: ModuleStorage by lazy { ModuleStorage(app) }
    val moduleLogStore: ModuleLogStore by lazy { ModuleLogStore() }
    val skillRegistry: SkillRegistry by lazy { SkillRegistry(app) }
    private val moduleScope by lazy { CoroutineScope(Dispatchers.IO + SupervisorJob()) }
    val moduleAgentProxy: ModuleAgentProxy by lazy {
        ModuleAgentProxy(database, credentialStore, providerFactory, moduleScope)
    }
    val moduleToolBridge: ModuleToolBridge by lazy { ModuleToolBridge(moduleRegistry, app) }

    val toolRegistry: ToolRegistry by lazy {
        ToolRegistry().apply {
            /* Built per request, so core.list_skills always carries the current
               skill index in its description and module tools appear as soon as
               a module is installed. Writing a skill needs files.write. */
            setDynamicProvider {
                val skillTools = listOf(
                    ListSkillsTool(skillRegistry),
                    LoadSkillTool(skillRegistry),
                    WriteSkillTool(skillRegistry),
                )
                skillTools + moduleRegistry.modules.value.flatMap { m ->
                    if (ModulePermission.AGENT_TOOLS !in m.manifest.permissions) return@flatMap emptyList()
                    m.manifest.tools.map { decl ->
                        ModuleTool(m.manifest.id, decl, moduleToolBridge)
                    }
                }
            }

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
            /* The agent may rewrite the master preferences document, but only
               after the user agreed — the rule is in the tool description. */
            register(UpdatePreferencesTool())
            /* The agent decides what counts as an artifact, so the Artifacts
               screen shows its picks instead of guessing from extensions. */
            register(RegisterArtifactTool())
            register(RunPreviewTool())
            register(SetPreviewEntryTool())
            register(StopPreviewTool())
            register(RefreshPreviewTool())
            register(GetConsoleLogsTool())
            register(GetPreviewStatusTool())
            register(CreateModuleTool())
            register(WriteModuleFileTool())
            register(ReadModuleFileTool())
            register(ListModuleFilesTool())
            register(InstallModuleTool())
            register(ListModulesTool())
            register(UninstallModuleTool())
            register(GetModuleLogsTool())
            register(TestModuleTool())
            register(HttpRequestTool())
            register(WebFetchTool())
            /* Folding the older turns into a summary happens on its own; this
               lets the agent ask for it between turns. */
            register(CompactContextTool())
            /* Snapshots of the project folder taken before each run, so a bad
               turn can be rolled back by the agent or from the chat header. */
            register(ListCheckpointsTool())
            register(RestoreCheckpointTool())
        }
    }

    val orchestrator: AgentOrchestrator by lazy {
        AgentOrchestrator(
            db = database, tools = toolRegistry, providerFactory = providerFactory,
            credentials = credentialStore, safBroker = safBroker,
            memoryRepo = memoryRepo, usageRepo = usageRepo,
            previewManager = previewManager,
            moduleRegistry = moduleRegistry,
            moduleLogStore = moduleLogStore,
            appContext = app,
        )
    }
}
