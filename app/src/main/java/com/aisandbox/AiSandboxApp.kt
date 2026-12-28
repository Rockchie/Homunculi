package com.aisandbox

import android.app.Application
import com.aisandbox.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class AiSandboxApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Blocking cleanup before UI opens — removes giant corrupt rows so
        // opening a project can't crash. Runs once per launch, fast.
        runBlocking {
            try {
                container.database.messageDao().clearHugeToolCalls()
                container.database.messageDao().deleteOrphanToolMessages()
                container.database.messageDao().deleteOversizedMessages()
            } catch (_: Throwable) { }
        }
        // Also do a sweep in the background for anything that slips through.
        CoroutineScope(Dispatchers.IO).launch {
            try {
                container.database.messageDao().deleteOversizedMessages()
            } catch (_: Throwable) { }
        }
    }
}
