package com.aisandbox.ui.projects

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aisandbox.data.ProjectRepository
import com.aisandbox.data.db.ProjectEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProjectListViewModel(private val projects: ProjectRepository) : ViewModel() {
    /** Everything, including the built-in scratch chat: this feeds the Chat list. */
    val items: StateFlow<List<ProjectEntity>> = projects.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Projects tab list: the scratch chat is hidden there. */
    val projectItems: StateFlow<List<ProjectEntity>> = projects.observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun create(name: String, instructions: String, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val p = projects.create(name, instructions)
            onCreated(p.id)
        }
    }

    /** Opens the project-less chat, creating it on first use. */
    fun ensureScratch(onReady: (String) -> Unit) {
        viewModelScope.launch {
            val p = projects.ensureScratch()
            onReady(p.id)
        }
    }
}
