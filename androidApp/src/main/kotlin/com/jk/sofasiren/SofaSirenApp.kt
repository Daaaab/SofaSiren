package com.jk.sofasiren

import android.app.Application
import com.jk.sofasiren.core.config.AppConfig
import com.jk.sofasiren.di.androidPlatformModule
import com.jk.sofasiren.di.fcmModule
import com.jk.sofasiren.di.sharedModules
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import timber.log.Timber

class SofaSirenApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Debug builds log everything, including the FCM token and each Signal. Release builds plant no tree, so nothing is logged.
        if (BuildConfig.DEBUG) Timber.plant(Timber.DebugTree())
        Timber.d("App started. Worker: %s, debug: %s", BuildConfig.WORKER_BASE_URL, BuildConfig.DEBUG)
        startKoin {
            androidContext(this@SofaSirenApp)
            modules(
                sharedModules + androidPlatformModule(this@SofaSirenApp, AppConfig(BuildConfig.WORKER_BASE_URL, BuildConfig.DEBUG)) +
                    fcmModule,
            )
        }
    }
}
