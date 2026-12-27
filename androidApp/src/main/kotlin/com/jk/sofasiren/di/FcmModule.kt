package com.jk.sofasiren.di

import com.jk.sofasiren.fcm.FcmPushTokenSource
import com.jk.sofasiren.pairing.domain.PushTokenSource
import org.koin.dsl.module

/** Firebase Cloud Messaging bindings for the shared pairing feature. */
val fcmModule = module {
    single<PushTokenSource> { FcmPushTokenSource() }
}
