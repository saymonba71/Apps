package com.smfta.appsbuild

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.WindowManager

class SmftaApp : Application() {

    private fun createNotificationChannel() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return
        val channel = android.app.NotificationChannel(
            "smfta_builds",
            getString(R.string.build_notification_channel),
            android.app.NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = "Build started and finished alerts" }
        getSystemService(android.app.NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                activity.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }

            override fun onActivityResumed(activity: Activity) {
                activity.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }

            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
}
