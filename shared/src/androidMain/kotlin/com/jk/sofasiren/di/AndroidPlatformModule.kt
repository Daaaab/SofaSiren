package com.jk.sofasiren.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.jk.sofasiren.core.config.AppConfig
import com.jk.sofasiren.core.network.createAndroidHttpClient
import com.jk.sofasiren.core.security.AndroidKeystoreSecretCipher
import com.jk.sofasiren.core.security.SecretCipher
import org.koin.dsl.module

/** Android bindings for what `sharedModules` expects: config, HttpClient, DataStore and the Keystore cipher. */
fun androidPlatformModule(context: Context, config: AppConfig) = module {
    single { config }
    single { createAndroidHttpClient(debug = config.debug) }
    single<DataStore<Preferences>> {
        PreferenceDataStoreFactory.create { context.filesDir.resolve("sofasiren.preferences_pb") }
    }
    single<SecretCipher> { AndroidKeystoreSecretCipher() }
}
