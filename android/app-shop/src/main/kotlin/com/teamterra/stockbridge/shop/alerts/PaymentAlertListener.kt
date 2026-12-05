package com.teamterra.stockbridge.shop.alerts

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Stockbridge's entry in Android's notification-access list. For now it ignores every notification: prompt 20
 * reads UPI payment alerts here, and only while the owner's notification consent is live.
 */
class PaymentAlertListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) = Unit
}
