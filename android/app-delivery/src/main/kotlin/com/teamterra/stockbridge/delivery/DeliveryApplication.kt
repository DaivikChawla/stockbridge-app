package com.teamterra.stockbridge.delivery

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import com.teamterra.stockbridge.core.data.realtime.RealtimeRepository
import com.teamterra.stockbridge.core.network.realtime.StreamTarget
import com.teamterra.stockbridge.delivery.push.DeliveryDeviceRegistrar
import com.teamterra.stockbridge.delivery.push.DeliveryPushSetup
import com.teamterra.stockbridge.feature.route.data.RouteRepository
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class DeliveryApplication :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var realtime: RealtimeRepository

    @Inject lateinit var registrar: DeliveryDeviceRegistrar

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        // The driver's app listens to the assigned route's stream (the driver projection: no prices). Only a delivery
        // partner opens it: an office login would get the office projection, and the app refuses other roles anyway.
        realtime.configure { session ->
            session.routeIds.firstOrNull()?.takeIf { RouteRepository.isDriver(session) }?.let(StreamTarget::Route)
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(realtime)
        // Push (task 26): only with a Firebase config on this build; the registrar also clears notifications on sign-out.
        DeliveryPushSetup.init(this)
        registrar.start()
    }
}
