package com.safewalk.app.notifications

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.safewalk.app.R

object NotificationHelper {

    const val CHANNEL_TRACKING = "journey_tracking"
    const val CHANNEL_ALERT = "movement_alert"
    const val TRACKING_NOTIFICATION_ID = 1001
    const val ALERT_NOTIFICATION_ID = 1002
    const val ACTION_IM_OK = "com.safewalk.app.action.IM_OK"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val tracking = NotificationChannel(
            CHANNEL_TRACKING,
            context.getString(R.string.notif_channel_tracking_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notif_channel_tracking_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(tracking)

        val alert = NotificationChannel(
            CHANNEL_ALERT,
            context.getString(R.string.notif_channel_alert_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notif_channel_alert_desc)
        }
        manager.createNotificationChannel(alert)
    }

    // Same behavior as tapping the launcher icon: brings the app back without restarting it
    private fun openAppIntent(context: Context): PendingIntent? {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        return PendingIntent.getActivity(
            context, 0, launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    fun buildTrackingNotification(context: Context): Notification {
        ensureChannels(context)
        return NotificationCompat.Builder(context, CHANNEL_TRACKING)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(context.getString(R.string.notif_tracking_title))
            .setContentText(context.getString(R.string.notif_tracking_text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.notif_tracking_text)))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent(context))
            .build()
    }

    private fun buildAlert(
        context: Context,
        title: String,
        text: String,
        ongoing: Boolean,
        alertAgain: Boolean
    ): Notification {
        ensureChannels(context)
        val okIntent = PendingIntent.getBroadcast(
            context, 1,
            Intent(context, AlertActionReceiver::class.java).setAction(ACTION_IM_OK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(context, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_warning)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .setOnlyAlertOnce(!alertAgain)
            .setContentIntent(openAppIntent(context))
            .addAction(0, context.getString(R.string.notif_action_ok), okIntent)
            .build()
    }

    @SuppressLint("MissingPermission")
    private fun notifyAlert(context: Context, notification: Notification) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        manager.notify(ALERT_NOTIFICATION_ID, notification)
    }

    fun showAlertCountdown(context: Context, secondsLeft: Int, isTest: Boolean, firstTime: Boolean) {
        val title = context.getString(
            if (isTest) R.string.notif_alert_test_title else R.string.notif_alert_countdown_title
        )
        val text = context.getString(R.string.notif_alert_countdown_text, secondsLeft)
        notifyAlert(context, buildAlert(context, title, text, ongoing = true, alertAgain = firstTime))
    }

    fun showAlertExpired(context: Context, isTest: Boolean) {
        val title = context.getString(
            if (isTest) R.string.notif_alert_test_title else R.string.notif_alert_expired_title
        )
        val text = context.getString(
            if (isTest) R.string.alert_message_expired_test else R.string.notif_alert_expired_text
        )
        notifyAlert(context, buildAlert(context, title, text, ongoing = false, alertAgain = true))
    }

    fun cancelAlert(context: Context) {
        NotificationManagerCompat.from(context).cancel(ALERT_NOTIFICATION_ID)
    }
}