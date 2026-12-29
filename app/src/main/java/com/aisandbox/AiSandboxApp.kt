package com.aisandbox

import android.app.Application
import com.aisandbox.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

class AiSandboxApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                File(filesDir, "last_crash.txt").writeText(throwable.stackTraceToString())
            } catch (_: Throwable) { }
            previous?.uncaughtException(thread, throwable)
        }
        container = AppContainer(this)
        migrateAgentCapabilities()
    }

    private fun migrateAgentCapabilities() {
        CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            try {
                val dao = container.database.agentDao()
                val all = dao.getAllOnce()
                var changed = false
                for (a in all) {
                    val s = a.allowedCapabilitiesJson
                    if (!s.contains("\"module.read\"") || !s.contains("\"module.write\"")) {
                        val trimmed = s.trimEnd()
                        val base = if (trimmed.endsWith("]")) trimmed.dropLast(1).trimEnd() else trimmed
                        val separator = if (base.endsWith("[")) "" else ","
                        val updated = "$base$separator\"module.read\",\"module.write\"]"
                        dao.insert(a.copy(allowedCapabilitiesJson = updated))
                        changed = true
                    }
                }
                if (changed) {
                    // no-op — just a marker if we later want logging
                }
            } catch (_: Throwable) { }
        }
    }
}
