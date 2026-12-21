package com.jk.sofasiren.di

import com.jk.sofasiren.core.config.AppConfig
import com.jk.sofasiren.pairing.data.network.WorkerApi
import com.jk.sofasiren.pairing.data.PairingLocalStore
import com.jk.sofasiren.pairing.data.PairingRepositoryImpl
import com.jk.sofasiren.pairing.domain.PairingRepository
import com.jk.sofasiren.pairing.ui.PairingViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Needs HttpClient, AppConfig, DataStore<Preferences> and SecretCipher, which each platform binds in its own module. */
val pairingModule = module {
    single { WorkerApi(client = get(), baseUrl = get<AppConfig>().workerBaseUrl) }
    single { PairingLocalStore(dataStore = get(), cipher = get()) }
    single<PairingRepository> { PairingRepositoryImpl(api = get(), store = get()) }
    viewModelOf(::PairingViewModel)
}
