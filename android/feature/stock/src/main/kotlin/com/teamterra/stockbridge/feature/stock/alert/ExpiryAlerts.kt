package com.teamterra.stockbridge.feature.stock.alert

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
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.teamterra.stockbridge.core.designsystem.R as DsR
import com.teamterra.stockbridge.core.model.api.StockItemOut
import com.teamterra.stockbridge.core.network.auth.TokenStore
import com.teamterra.stockbridge.core.network.http.ApiResult
import com.teamterra.stockbridge.feature.stock.R
import com.teamterra.stockbridge.feature.stock.data.StockApi
import com.teamterra.stockbridge.feature.stock.data.StockRules
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Duration
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * The daily expiry alert (task 23): once a day, around 9:00 shop time, one local notification sums up the stock that
 * will expire here or needs a claim within a week. Tapping it opens Stock on Expiring, where each item says what
 * Stockbridge is doing about it. Only for the shop's owner; nothing is posted when notifications are off.
 */
object ExpiryAlerts {
    const val CHANNEL = "expiry"
    private const val WORK = "expiry-alert"
    private const val TAG = "expiry"
    private const val ID = 23
    private const val HOUR = 9
    private const val MAX_NAMES = 3
    val ShopZone: ZoneId = ZoneId.of("Asia/Kolkata")

    /** Schedules the daily run (kept if it is already scheduled). Call at app start. */
    fun schedule(context: Context, now: ZonedDateTime = ZonedDateTime.now(ShopZone)) {
        val request =
            PeriodicWorkRequestBuilder<ExpiryAlertWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(delayToNextRun(now).toMinutes(), TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Time from [now] to the next 9:00 in the shop's zone. */
    fun delayToNextRun(now: ZonedDateTime): Duration {
        val today = now.withZoneSameInstant(ShopZone).toLocalDate().atTime(LocalTime.of(HOUR, 0)).atZone(ShopZone)
        val next = if (today.isAfter(now)) today else today.plusDays(1)
        return Duration.between(now, next)
    }

    /** The link the notification opens: Stock on Expiring, for this shop only (checked against the login). */
    fun link(shopId: String): Uri = Uri.parse("stockbridge://shop/$shopId/stock/expiring")

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val system = context.getSystemService(NotificationManager::class.java) ?: return
        system.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.stock_alert_channel), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.stock_alert_channel_desc) }
        )
    }

    /** The alert's title and text for [items] (the names of up to three, then "and N more"). */
    fun words(context: Context, items: List<StockItemOut>): Pair<String, String> {
        val res = context.resources
        val title = res.getQuantityString(R.plurals.stock_alert_title, items.size, items.size)
        val names = items.take(MAX_NAMES).joinToString(", ") { it.name }
        val more = items.size - MAX_NAMES
        val body = if (more >
            0
        ) {
            context.getString(R.string.stock_alert_body_more, names, more)
        } else {
            context.getString(R.string.stock_alert_body, names)
        }
        return title to body
    }

    fun post(context: Context, shopId: String, items: List<StockItemOut>) {
        val allowed =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!allowed) return
        createChannel(context)
        val (title, body) = words(context, items)
        val open =
            PendingIntent.getActivity(
                context,
                ID,
                Intent(Intent.ACTION_VIEW, link(shopId)).setPackage(context.packageName).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        val notification =
            NotificationCompat
                .Builder(context, CHANNEL)
                .setSmallIcon(DsR.drawable.sb_ic_inventory_2)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(open)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .build()
        @Suppress("MissingPermission") // checked above
        NotificationManagerCompat.from(context).notify(TAG, ID, notification)
    }
}

/** One daily run: reads the signed-in owner's shelf and posts the summary when something needs them this week. */
@HiltWorker
class ExpiryAlertWorker
@AssistedInject
constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val tokens: TokenStore,
    private val api: StockApi
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val session = tokens.current() ?: return Result.success()
        if (!session.role.equals(OWNER, ignoreCase = true)) return Result.success() // a helper's phone gets no owner alerts
        val shop = session.shopIds.firstOrNull() ?: return Result.success()
        return when (val r = api.stock(shop)) {
            is ApiResult.Ok -> {
                val items = StockRules.alertItems(r.value.items)
                // Signed out or switched while reading: never post for a login that is gone.
                if (items.isNotEmpty() && tokens.current()?.token == session.token) ExpiryAlerts.post(applicationContext, shop, items)
                Result.success()
            }

            is ApiResult.Failure -> if (runAttemptCount < MAX_TRIES) Result.retry() else Result.success()
        }
    }

    private companion object {
        const val OWNER = "SHOP_OWNER"
        const val MAX_TRIES = 3
    }
}
