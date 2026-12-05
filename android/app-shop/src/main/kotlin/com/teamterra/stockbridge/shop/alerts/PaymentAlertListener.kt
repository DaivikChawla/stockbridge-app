package com.teamterra.stockbridge.shop.alerts

import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.teamterra.stockbridge.core.data.di.ApplicationScope
import com.teamterra.stockbridge.feature.counter.data.CounterRepository
import com.teamterra.stockbridge.feature.counter.data.CounterRules
import com.teamterra.stockbridge.feature.counter.data.Gate
import com.teamterra.stockbridge.feature.counter.upi.UpiAlert
import com.teamterra.stockbridge.feature.counter.upi.UpiParser
import com.teamterra.stockbridge.feature.counter.upi.notificationHash
import com.teamterra.stockbridge.shop.BuildConfig
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Reads UPI "money received" alerts (prompt 20). The order of checks is the privacy rule:
 * 1. the posting app is one of the UPI apps (everything else returns before any of its text is touched);
 * 2. someone is signed in and the owner's `notification_access` consent is live on the server;
 * 3. only then the title and text are read and parsed, here, and only the app, the amount in paise, the post time
 *    and an opaque digest leave this class. The payer's name is never kept, logged or sent.
 *
 * Debug builds also read `adb shell cmd notification post` (the shell package) for emulator tests, reported as
 * Simulated.
 */
@AndroidEntryPoint
class PaymentAlertListener : NotificationListenerService() {
    @Inject lateinit var counter: CounterRepository

    @Inject @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onListenerConnected() {
        connected.value = true
    }

    override fun onListenerDisconnected() {
        connected.value = false
        // Samsung can unbind a listener under memory pressure: ask to be bound again.
        requestRebind(ComponentName(this, PaymentAlertListener::class.java))
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (!UpiParser.watches(sbn.packageName, ALLOW_SHELL)) return
        if (System.currentTimeMillis() - sbn.postTime > CounterRules.STALE_ALERT_MS) return // a re-post, not a sale now
        scope.launch {
            if (counter.alertsGate() != Gate.Allowed) return@launch
            val n = sbn.notification ?: return@launch
            val extras = n.extras
            val alert =
                UpiAlert(
                    packageName = sbn.packageName,
                    title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
                    titleBig = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString(),
                    text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
                    bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
                    isGroupSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0
                )
            val credit = UpiParser.parse(alert, ALLOW_SHELL) ?: return@launch
            val hash = notificationHash(credit.app, credit.amountPaise, credit.ref ?: sbn.key, if (credit.ref != null) 0 else n.`when`)
            counter.onAlert(credit, sbn.postTime, hash)
        }
    }

    companion object {
        private val ALLOW_SHELL = BuildConfig.DEBUG

        private val connected = MutableStateFlow(false)

        /** Whether Android has this listener bound now (it can be granted in Settings yet unbound). */
        val isConnected: StateFlow<Boolean> = connected
    }
}
