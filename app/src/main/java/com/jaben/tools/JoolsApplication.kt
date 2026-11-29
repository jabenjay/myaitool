package com.jaben.tools

import android.app.Application
import com.jaben.tools.data.AppLogManager
import com.jaben.tools.tools.git.BuildMonitorManager

class JoolsApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLogManager.init(this)
        BuildMonitorManager.resumeIfSavedConfig(this)
    }
}
