package com.aisandbox.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.aisandbox.di.AppContainer
import com.aisandbox.ui.projects.ProjectListScreen
import com.aisandbox.ui.projects.ProjectListViewModel
import com.aisandbox.ui.settings.ProviderConfigScreen
import com.aisandbox.ui.workspace.WorkspaceScreen

@Composable
fun AppNav(container: AppContainer) {
    val nav = rememberNavController()
    NavHost(nav, startDestination = "projects") {
        composable("projects") {
            val vm: ProjectListViewModel = viewModel(factory = object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    @Suppress("UNCHECKED_CAST")
                    return ProjectListViewModel(container.projectRepo) as T
                }
            })
            ProjectListScreen(
                vm = vm,
                onOpenProject = { nav.navigate("workspace/$it") },
                onOpenSettings = { nav.navigate("settings") },
            )
        }
        composable("workspace/{projectId}") { back ->
            val id = back.arguments?.getString("projectId") ?: return@composable
            WorkspaceScreen(projectId = id, onBack = { nav.popBackStack() }, container = container)
        }
        composable("settings") {
            ProviderConfigScreen(container = container, onBack = { nav.popBackStack() })
        }
    }
}
