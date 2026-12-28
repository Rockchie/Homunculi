package com.aisandbox

import android.app.Application
import com.aisandbox.di.AppContainer

class AiSandboxApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
