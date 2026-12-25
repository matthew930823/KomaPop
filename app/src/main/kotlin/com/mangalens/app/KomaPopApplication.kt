package com.mangalens.app

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.mangalens.app.service.TranslationQueueCoordinator

class KomaPopApplication : Application() {
    val coordinator: TranslationQueueCoordinator by lazy {
        TranslationQueueCoordinator(this)
    }

    @Volatile
    private var startedActivityCount: Int = 0

    val isAppInForeground: Boolean
        get() = startedActivityCount > 0

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedActivityCount++
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}
