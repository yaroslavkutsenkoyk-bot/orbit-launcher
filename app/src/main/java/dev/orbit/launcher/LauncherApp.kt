package dev.orbit.launcher

import android.app.Application
import dev.orbit.launcher.data.AppRepository
import dev.orbit.launcher.data.FrequentAppsSource
import dev.orbit.launcher.data.Prefs

class LauncherApp : Application() {
    lateinit var prefs: Prefs
        private set
    lateinit var apps: AppRepository
        private set
    lateinit var frequent: FrequentAppsSource
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        apps = AppRepository(this, prefs)
        frequent = FrequentAppsSource(this, apps)
        apps.onLaunch = frequent::recordLaunch
    }
}

val android.content.Context.launcherApp: LauncherApp
    get() = applicationContext as LauncherApp
