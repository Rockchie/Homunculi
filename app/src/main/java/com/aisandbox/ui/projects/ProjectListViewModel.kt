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
    val items: StateFlow<List<ProjectEntity>> = projects.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun create(name: String, instructions: String, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val p = projects.create(name, instructions)
            onCreated(p.id)
        }
    }
}
