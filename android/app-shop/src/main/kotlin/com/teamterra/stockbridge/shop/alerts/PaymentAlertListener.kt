package com.teamterra.stockbridge.shop.alerts

import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.teamterra.stockbridge.core.data.di.ApplicationScope
import com.teamterra.stockbridge.feature.counter.data.CheckedAlert
import com.teamterra.stockbridge.feature.counter.data.CounterRepository
import com.teamterra.stockbridge.feature.counter.data.CounterRules
import com.teamterra.stockbridge.feature.counter.upi.UpiAlert
import com.teamterra.stockbridge.feature.counter.upi.UpiParser
import com.teamterra.stockbridge.shop.BuildConfig
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * Reads UPI "money received" alerts (prompt 20). The order of checks is the privacy rule:
 * 1. the posting app is one of the UPI apps (everything else returns before any of its text is touched);
 * 2. someone is signed in and the server confirms, now, that the owner's `notification_access` consent is live (a
 *    cached grant never counts). If the server can't answer, the notification is held unread for at most 30 s while
 *    it is asked again; then it is dropped unread and the owner is told (ADR-027);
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

    /** Alerts waiting for the consent check: cancelled, unread, if Android unbinds the listener. */
    private val checks = mutableSetOf<Job>()

    override fun onListenerConnected() {
        counter.listenerConnected.value = true
    }

    override fun onListenerDisconnected() {
        counter.listenerConnected.value = false
        synchronized(checks) { checks.toList() }.forEach { it.cancel() }
        // Samsung can unbind a listener under memory pressure: ask to be bound again.
        requestRebind(ComponentName(this, PaymentAlertListener::class.java))
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (!UpiParser.watches(sbn.packageName, ALLOW_SHELL)) return
        if (System.currentTimeMillis() - sbn.postTime > CounterRules.STALE_ALERT_MS) return // a re-post, not a sale now
        val job =
            scope.launch(start = CoroutineStart.LAZY) {
                // The notification's identity is reserved before the consent check, so a repost can't race the first
                // callback; then one snapshot of session and shop, with the alerts consent confirmed by the server for
                // it now. Nothing is read until then, and only under that ticket, checked right before the read.
                counter.admitAlert(sbn.key, sbn.postTime) { checked ->
                    ensureActive() // the listener was unbound meanwhile: nothing is read
                    read(sbn, checked)
                }
            }
        synchronized(checks) { checks += job }
        job.invokeOnCompletion { synchronized(checks) { checks -= job } }
        job.start()
    }

    private fun read(sbn: StatusBarNotification, checked: CheckedAlert) {
        val n = sbn.notification ?: return
        val extras = n.extras
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val rawBigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val messageText =
            if (rawBigText.isNullOrBlank() && rawText.isNullOrBlank()) {
                NotificationCompat.MessagingStyle
                    .extractMessagingStyleFromNotification(n)
                    ?.messages
                    ?.lastOrNull()
                    ?.text
                    ?.toString()
            } else {
                rawText
            }
        val alert =
            UpiAlert(
                packageName = sbn.packageName,
                title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
                titleBig = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString(),
                text = messageText,
                bigText = rawBigText,
                isGroupSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0
            )
        val credit = UpiParser.parse(alert, ALLOW_SHELL) ?: return
        // The notification's own identity (Android key, first `when`), kept across updates that add a UPI reference.
        val hash = counter.alertHash(credit.app, credit.amountPaise, sbn.key, n.`when`)
        counter.onAlert(credit, sbn.postTime, hash, checked.ticket, late = checked.late)
    }

    private companion object {
        val ALLOW_SHELL = BuildConfig.DEBUG
    }
}
