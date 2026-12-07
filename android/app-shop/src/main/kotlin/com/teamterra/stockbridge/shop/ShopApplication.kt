package com.teamterra.stockbridge.shop

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import com.teamterra.stockbridge.core.data.di.ApplicationScope
import com.teamterra.stockbridge.core.data.realtime.RealtimeRepository
import com.teamterra.stockbridge.core.network.realtime.StreamTarget
import com.teamterra.stockbridge.feature.requests.data.RequestsRepository
import com.teamterra.stockbridge.feature.stock.alert.ExpiryAlerts
import com.teamterra.stockbridge.shop.push.DeviceRegistrar
import com.teamterra.stockbridge.shop.push.OfferNotifier
import com.teamterra.stockbridge.shop.push.PushSetup
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@HiltAndroidApp
class ShopApplication :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var realtime: RealtimeRepository

    @Inject lateinit var notifier: OfferNotifier

    @Inject lateinit var registrar: DeviceRegistrar

    @Inject lateinit var requests: RequestsRepository

    @Inject @ApplicationScope
    lateinit var scope: CoroutineScope

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        // The shop app listens to its own shop's stream while it is in the foreground.
        realtime.configure { session -> session.shopIds.firstOrNull()?.let(StreamTarget::Shop) }
        ProcessLifecycleOwner.get().lifecycle.addObserver(realtime)
        // Push (task 22): only with a Firebase config on this build (ADR-029).
        PushSetup.init(this)
        notifier.createChannels()
        registrar.start()
        // An offer answered, withdrawn or expired anywhere: its notification goes.
        scope.launch { requests.closed.collect(notifier::cancelOffer) }
        // The daily expiry alert (task 23): around 9:00 shop time, for the signed-in owner only.
        ExpiryAlerts.createChannel(this)
        ExpiryAlerts.schedule(this)
    }
}
