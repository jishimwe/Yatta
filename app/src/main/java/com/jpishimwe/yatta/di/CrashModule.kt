package com.jpishimwe.yatta.di

import android.content.Context
import android.os.Build
import com.jpishimwe.yatta.BuildConfig
import com.jpishimwe.yatta.data.crash.CrashLogStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

/**
 * Crash/ANR visibility dependencies (crash-visibility-plan Layer 3). [CrashLogStore] is pure JVM
 * (its own KDoc), so `Context` is used only to resolve `filesDir` and to build the one-line
 * device/build string captured once here — never inside the crash handler itself, which must stay
 * allocation-light and binder-call-free (`CrashLogStore.buildCrashHandler`'s KDoc).
 */
@Module
@InstallIn(SingletonComponent::class)
object CrashModule {
    @Provides
    @Singleton
    fun provideCrashLogStore(
        @ApplicationContext context: Context,
    ): CrashLogStore {
        val dir = File(context.filesDir, "crash-logs")
        return CrashLogStore(crashDir = dir, deviceInfo = buildDeviceInfo())
    }

    /** All four `BuildConfig` fields are compile-time constants (settings-about-plan's
     * `buildConfig = true`), so this needs no `PackageManager` call at all. */
    private fun buildDeviceInfo(): String =
        "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} " +
            "(API ${Build.VERSION.SDK_INT}) · ${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()} · " +
            "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) " +
            "${BuildConfig.BUILD_TYPE} ${BuildConfig.GIT_SHA}"
}
