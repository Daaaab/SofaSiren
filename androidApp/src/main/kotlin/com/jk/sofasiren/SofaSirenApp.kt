package com.jk.sofasiren

import android.app.Application
import com.jk.sofasiren.core.config.AppConfig
import com.jk.sofasiren.di.androidPlatformModule
import com.jk.sofasiren.di.sharedModules
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class SofaSirenApp : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@SofaSirenApp)
            modules(sharedModules + androidPlatformModule(this@SofaSirenApp, AppConfig(BuildConfig.WORKER_BASE_URL, BuildConfig.DEBUG)))
        }
    }
}
