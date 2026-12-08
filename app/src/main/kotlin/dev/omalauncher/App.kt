package dev.omalauncher

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import dev.omalauncher.backup.Backups
import dev.omalauncher.system.AppLanguage
import dev.omalauncher.widgets.lang.MeshKernels
import dev.omalauncher.widgets.render.NativeMeshKernel

class App : Application() {
    val runtime by lazy { Runtime(this) }

    /** Phone build: settings kept on Feather; see [Backups]. */
    val backups by lazy { Backups(this) }

    override fun onCreate() {
        super.onCreate()
        MeshKernels.kernel = NativeMeshKernel
        // Phone build: a restore staged before the restart goes in before anything reads what it replaces.
        // Only in the launcher's own process, not the one that restarted it.
        // Neither may ever take home down: both catch their own failures, and this is the last guard.
        if (getProcessName() == packageName) {
            runCatching { backups.applyStaged() }
            runCatching { backups.ensureScheduled() }
        }
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        AppLanguage.load(this, base)
    }

    override fun getResources(): Resources = AppLanguage.resources(baseContext, super.getResources())

    override fun onConfigurationChanged(newConfig: Configuration) {
        // Android has set the default Locale back to the phone's.
        AppLanguage.applyDefault()
        super.onConfigurationChanged(newConfig)
    }
}
