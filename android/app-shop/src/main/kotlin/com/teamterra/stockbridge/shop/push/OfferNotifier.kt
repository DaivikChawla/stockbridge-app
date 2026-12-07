package com.teamterra.stockbridge.shop.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.feature.counter.data.AlertTicket
import com.teamterra.stockbridge.shop.MainActivity
import com.teamterra.stockbridge.shop.R
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * What a notification action may answer: the offer, the count shown, and the login (server, user, token digest,
 * shop) it was shown to. The receiver answers only if the phone is still signed in as exactly that login.
 */
data class OfferTicket(val alert: AlertTicket, val requestId: String, val qty: Int) {
    fun into(intent: Intent): Intent = intent
        .putExtra(EXTRA_USER, alert.userId)
        .putExtra(EXTRA_SHOP, alert.shopId)
        .putExtra(EXTRA_BASE, alert.baseUrl)
        .putExtra(EXTRA_LOGIN, alert.login)
        .putExtra(EXTRA_REQUEST, requestId)
        .putExtra(EXTRA_QTY, qty)

    companion object {
        private const val EXTRA_USER = "ticket_user"
        private const val EXTRA_SHOP = "ticket_shop"
        private const val EXTRA_BASE = "ticket_base"
        private const val EXTRA_LOGIN = "ticket_login"
        private const val EXTRA_REQUEST = "ticket_request"
        private const val EXTRA_QTY = "ticket_qty"

        fun from(intent: Intent): OfferTicket? {
            val user = intent.getStringExtra(EXTRA_USER) ?: return null
            val shop = intent.getStringExtra(EXTRA_SHOP) ?: return null
            val base = intent.getStringExtra(EXTRA_BASE) ?: return null
            val login = intent.getStringExtra(EXTRA_LOGIN) ?: return null
            val request = intent.getStringExtra(EXTRA_REQUEST) ?: return null
            val qty = intent.getIntExtra(EXTRA_QTY, -1).takeIf { it > 0 } ?: return null
            return OfferTicket(AlertTicket(user, shop, base, login), request, qty)
        }
    }
}

/** The notification for one offer, a bill that needs a tap, or the result of an answer from the shade. */
class OfferNotifier(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    /** Posting and the sign-out cleanup take turns, so a late push can't land after the old login's notices go. */
    private val lock = Mutex()

    suspend fun <T> posting(block: suspend () -> T): T = lock.withLock { block() }

    /** Every notification of the signed-out login goes. */
    suspend fun clearAll() = lock.withLock { manager.cancelAll() }

    fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val system = context.getSystemService(NotificationManager::class.java) ?: return
        system.createNotificationChannel(
            NotificationChannel(CHANNEL_OFFERS, context.getString(R.string.notif_channel_offers), NotificationManager.IMPORTANCE_HIGH)
                .apply { description = context.getString(R.string.notif_channel_offers_desc) }
        )
        system.createNotificationChannel(
            NotificationChannel(CHANNEL_BILLS, context.getString(R.string.notif_channel_bills), NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    /**
     * An offer with its summary in the owner's language. [ticket] null (a helper, or Android 10 to 11 with no unlock
     * check for actions) shows the tap only.
     */
    fun showOffer(login: String, requestId: String, shopId: String, title: String, body: String, ticket: OfferTicket?) {
        val builder =
            base(CHANNEL_OFFERS, title, body)
                .setContentIntent(open(link(shopId, "requests", requestId), requestId.hashCode()))
                .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
        if (ticket != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.addAction(action(ticket, OfferActionReceiver.APPROVE, R.string.notif_approve))
            builder.addAction(action(ticket, OfferActionReceiver.DECLINE, R.string.notif_decline))
        }
        post(tag(login, requestId), builder)
    }

    /** No details could be read in time: a plain note; opening the app shows the offer. */
    fun showGenericOffer(login: String, requestId: String, shopId: String) {
        val builder =
            base(CHANNEL_OFFERS, context.getString(R.string.notif_offer_title), context.getString(R.string.notif_offer_body))
                .setContentIntent(open(link(shopId, "requests", requestId), requestId.hashCode()))
        post(tag(login, requestId), builder)
    }

    fun showBill(login: String, saleId: String, shopId: String) {
        val builder =
            base(CHANNEL_BILLS, context.getString(R.string.notif_bill_title), context.getString(R.string.notif_bill_body))
                .setContentIntent(open(link(shopId, "sales", saleId), saleId.hashCode()))
        post(tag(login, "sale:$saleId"), builder)
    }

    /** The driver's count waits for the owner (task 26): tapping opens it. */
    fun showCount(login: String, stopId: String, shopId: String) {
        val builder =
            base(CHANNEL_BILLS, context.getString(R.string.notif_count_title), context.getString(R.string.notif_count_body))
                .setContentIntent(open(link(shopId, "deliveries", stopId), stopId.hashCode()))
        post(tag(login, "count:$stopId"), builder)
    }

    /**
     * Replaces an offer's notification with what its answer did; tapping opens the offer. It has its own id, so the
     * "offer closed" cancel that the answer itself triggers can't remove it.
     */
    fun showResult(login: String, requestId: String, shopId: String, text: String) {
        manager.cancel(tag(login, requestId), ID)
        val builder =
            base(CHANNEL_OFFERS, text, null)
                .setContentIntent(open(link(shopId, "requests", requestId), requestId.hashCode()))
                .setOnlyAlertOnce(true)
                .setTimeoutAfter(RESULT_TIMEOUT_MS)
        post(tag(login, "result:$requestId"), builder)
    }

    fun cancel(login: String, requestId: String) = manager.cancel(tag(login, requestId), ID)

    /** An offer closed anywhere (answered, withdrawn, expired): its notice goes, whichever login it was shown to. */
    fun cancelOffer(requestId: String) {
        val system = context.getSystemService(NotificationManager::class.java) ?: return
        system.activeNotifications.filter { it.id == ID && it.tag?.endsWith("|$requestId") == true }.forEach { manager.cancel(it.tag, ID) }
    }

    /**
     * Every notification is tagged with the login it was shown to (task 24): a stale shade action from an old login
     * can only touch that login's notices, never the next login's notice for the same offer.
     */
    private fun tag(login: String, key: String) = "$login|$key"

    private fun base(channel: String, title: String, body: String?) = NotificationCompat
        .Builder(context, channel)
        .setSmallIcon(DsR.drawable.sb_ic_inbox)
        .setContentTitle(title)
        .apply { body?.let { setContentText(it).setStyle(NotificationCompat.BigTextStyle().bigText(it)) } }
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setAutoCancel(true)

    /** Tagged with the full id (no hash), so two offers never share a notification. */
    private fun post(tag: String, builder: NotificationCompat.Builder) {
        val allowed =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (allowed) manager.notify(tag, ID, builder.build())
    }

    private fun open(uri: Uri, code: Int): PendingIntent = PendingIntent.getActivity(
        context,
        code,
        Intent(Intent.ACTION_VIEW, uri, context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /**
     * Each (offer, action) has its own data URI with the full offer id, so two offers' buttons are never the same
     * PendingIntent (a request-code hash alone could collide and swap the extras).
     */
    private fun action(ticket: OfferTicket, which: String, label: Int): NotificationCompat.Action {
        val intent =
            ticket.into(
                Intent(context, OfferActionReceiver::class.java)
                    .setAction(which)
                    .setData(Uri.parse(actionKey(ticket, which)))
            )
        val pending =
            PendingIntent.getBroadcast(
                context,
                actionKey(ticket, which).hashCode(),
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        return NotificationCompat.Action
            .Builder(null, context.getString(label), pending)
            // Android 12+: the phone must be unlocked before the answer is sent.
            .setAuthenticationRequired(true)
            .build()
    }

    companion object {
        const val CHANNEL_OFFERS = "offers"
        const val CHANNEL_BILLS = "bills"
        private const val RESULT_TIMEOUT_MS = 60_000L

        /** One id for all; the tag (the full offer or sale id) tells notifications apart. */
        private const val ID = 1

        /**
         * An action's identity: the offer, the action and the login it was issued to (server, shop, user, token
         * digest). A button shown to one login is never the same PendingIntent as one shown to another, so
         * FLAG_UPDATE_CURRENT can never move a retained button's ticket to a new login.
         */
        fun actionKey(ticket: OfferTicket, which: String): String = buildString {
            append("stockbridge-action://offer/").append(enc(ticket.requestId))
            append('/').append(enc(which))
            append("?server=").append(enc(ticket.alert.baseUrl))
            append("&shop=").append(enc(ticket.alert.shopId))
            append("&user=").append(enc(ticket.alert.userId))
            append("&login=").append(enc(ticket.alert.login))
        }

        private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")

        fun link(shopId: String, kind: String, id: String): Uri = Uri.parse("stockbridge://shop/$shopId/$kind/$id")
    }
}
