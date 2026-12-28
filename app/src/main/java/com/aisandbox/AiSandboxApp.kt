package com.aisandbox

import android.app.Application
import com.aisandbox.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AiSandboxApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                container.database.messageDao().clearHugeToolCalls()
                container.database.messageDao().deleteOrphanToolMessages()
                container.database.messageDao().truncateLargeContents()
            } catch (_: Throwable) { }
        }
    }
}
