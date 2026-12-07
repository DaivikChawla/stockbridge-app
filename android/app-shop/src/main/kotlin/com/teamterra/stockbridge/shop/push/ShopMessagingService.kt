package com.teamterra.stockbridge.shop.push

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.teamterra.stockbridge.core.data.di.ApplicationScope
import com.teamterra.stockbridge.shop.R
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** FCM for the shop app: data-only messages from the server's push dispatcher (ids and a deep link only). */
@AndroidEntryPoint
class ShopMessagingService : FirebaseMessagingService() {
    @Inject lateinit var handler: PushHandler

    @Inject lateinit var notifier: OfferNotifier

    @Inject lateinit var registrar: DeviceRegistrar

    override fun onNewToken(token: String) = registrar.onNewToken(token)

    /** Runs on FCM's own background thread, which may block until it returns (about 10 s for high priority). */
    override fun onMessageReceived(message: RemoteMessage) {
        runBlocking {
            val session = handler.current() ?: return@runBlocking
            val out = handler.handle(message.data)
            // Under the notifier's lock, with the login checked once more: a sign-out's cleanup can't run in between.
            notifier.posting { if (handler.sameLogin(session)) show(session.loginId, out) }
        }
    }

    private fun show(login: String, out: PushOutcome) {
        when (out) {
            is PushOutcome.Offer -> notifier.showOffer(login, out.requestId, out.shopId, out.title, out.body, out.ticket)
            is PushOutcome.GenericOffer -> notifier.showGenericOffer(login, out.requestId, out.shopId)
            is PushOutcome.Bill -> notifier.showBill(login, out.saleId, out.shopId)
            is PushOutcome.Count -> notifier.showCount(login, out.stopId, out.shopId)
            PushOutcome.Dropped, PushOutcome.Silent -> Unit
        }
    }
}

/** Approve or Decline from the notification shade (not exported; the system delivers it after the phone is unlocked). */
@AndroidEntryPoint
class OfferActionReceiver : BroadcastReceiver() {
    @Inject lateinit var actions: OfferActionHandler

    @Inject lateinit var notifier: OfferNotifier

    @Inject @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val ticket = OfferTicket.from(intent) ?: return
        val approve = intent.action == APPROVE
        if (!approve && intent.action != DECLINE) return
        val pending = goAsync()
        scope.launch {
            try {
                val text =
                    when (actions.act(ticket, approve)) {
                        ActionOutcome.SavedYes -> context.getString(R.string.notif_saved_yes, ticket.qty)
                        ActionOutcome.SavedNo -> context.getString(R.string.notif_saved_no)
                        ActionOutcome.Already -> context.getString(R.string.notif_already)
                        ActionOutcome.Changed -> context.getString(R.string.notif_changed)
                        ActionOutcome.OpenApp -> context.getString(R.string.notif_open_app)
                    }
                // A result only for the login the button was issued to; otherwise its notification just goes.
                notifier.posting {
                    if (actions.stillSignedIn(ticket)) {
                        notifier.showResult(ticket.alert.login, ticket.requestId, ticket.alert.shopId, text)
                    } else {
                        notifier.cancel(ticket.alert.login, ticket.requestId)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val APPROVE = "com.teamterra.stockbridge.shop.offer.APPROVE"
        const val DECLINE = "com.teamterra.stockbridge.shop.offer.DECLINE"
    }
}
