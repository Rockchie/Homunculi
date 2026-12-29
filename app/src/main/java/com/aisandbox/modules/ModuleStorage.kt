package com.aisandbox.modules

import android.content.Context

class ModuleStorage(context: Context) {
    private val prefs = context.getSharedPreferences("module_storage", Context.MODE_PRIVATE)

    fun get(moduleId: String, key: String): String? =
        prefs.getString("$moduleId::$key", null)

    fun set(moduleId: String, key: String, value: String) {
        prefs.edit().putString("$moduleId::$key", value).apply()
    }

    fun remove(moduleId: String, key: String) {
        prefs.edit().remove("$moduleId::$key").apply()
    }
}
