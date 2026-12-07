package com.jaben.tools

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.jaben.tools.data.AppCacheCleaner
import com.jaben.tools.data.AppLogManager
import com.jaben.tools.tools.git.BuildMonitorManager
import java.lang.ref.WeakReference

class JoolsApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLogManager.init(this)
        AppCacheCleaner.scheduleAutoCleanup(this)
        BuildMonitorManager.resumeIfSavedConfig(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                currentActivityRef = WeakReference(activity)
            }
            override fun onActivityStarted(activity: Activity) {
                currentActivityRef = WeakReference(activity)
            }
            override fun onActivityResumed(activity: Activity) {
                currentActivityRef = WeakReference(activity)
            }
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    companion object {
        @Volatile
        var currentActivityRef: WeakReference<Activity>? = null
    }
}
