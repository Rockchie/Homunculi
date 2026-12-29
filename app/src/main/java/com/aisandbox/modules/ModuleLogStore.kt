package com.aisandbox.modules

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class ModuleLogStore {
    private val _logs = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val logs: StateFlow<Map<String, List<String>>> = _logs

    fun append(moduleId: String, line: String) {
        val current = _logs.value[moduleId] ?: emptyList()
        val next = (current + line).takeLast(300)
        _logs.value = _logs.value + (moduleId to next)
    }

    fun get(moduleId: String): List<String> = _logs.value[moduleId] ?: emptyList()

    fun clear(moduleId: String) {
        _logs.value = _logs.value - moduleId
    }
}
