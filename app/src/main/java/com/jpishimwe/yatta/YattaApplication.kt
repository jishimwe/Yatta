package com.jpishimwe.yatta

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.jpishimwe.yatta.data.crash.CrashLogStore
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class YattaApplication :
    Application(),
    Configuration.Provider {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var crashLogStore: CrashLogStore

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        // Injection is available post-super.onCreate(), same as workerFactory above. The
        // sub-millisecond window before this line is uncoverable regardless and acceptable
        // (crash-visibility-plan task 6) — chains to the previously-installed handler
        // (RuntimeInit's KillApplicationHandler) so the OS still shows its crash dialog / kills the
        // process / reports to Play on a published build.
        Thread.setDefaultUncaughtExceptionHandler(
            crashLogStore.buildCrashHandler(Thread.getDefaultUncaughtExceptionHandler()),
        )
    }
}
