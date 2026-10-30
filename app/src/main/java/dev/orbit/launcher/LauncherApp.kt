package dev.orbit.launcher

import android.app.Application
import dev.orbit.launcher.data.AppRepository
import dev.orbit.launcher.data.Prefs

class LauncherApp : Application() {
    lateinit var prefs: Prefs
        private set
    lateinit var apps: AppRepository
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        apps = AppRepository(this, prefs)
    }
}

val android.content.Context.launcherApp: LauncherApp
    get() = applicationContext as LauncherApp
