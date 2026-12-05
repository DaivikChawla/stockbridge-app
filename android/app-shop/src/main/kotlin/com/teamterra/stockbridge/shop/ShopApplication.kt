package com.teamterra.stockbridge.shop

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Configuration
import com.teamterra.stockbridge.core.data.realtime.RealtimeRepository
import com.teamterra.stockbridge.core.network.realtime.StreamTarget
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class ShopApplication :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var realtime: RealtimeRepository

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        // The shop app listens to its own shop's stream while it is in the foreground.
        realtime.configure { session -> session.shopIds.firstOrNull()?.let(StreamTarget::Shop) }
        ProcessLifecycleOwner.get().lifecycle.addObserver(realtime)
    }
}
