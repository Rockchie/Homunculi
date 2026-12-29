package com.aisandbox

import android.app.Application
import com.aisandbox.di.AppContainer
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
    }
}
