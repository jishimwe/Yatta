package com.jpishimwe.yatta

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * Application entry point. Annotated with [HiltAndroidApp] so Hilt can generate the
 * dependency-injection container for the whole app.
 *
 * The WorkManager [androidx.work.Configuration.Provider] + [androidx.hilt.work.HiltWorkerFactory]
 * wiring lands in Phase 2, alongside the first worker (library scan).
 */
@HiltAndroidApp
class YattaApplication : Application()
