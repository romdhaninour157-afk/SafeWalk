package com.safewalk.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.safewalk.app.services.MovementAlertCenter

/** Handles the "I'm OK" button of the movement alert notification. */
class AlertActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == NotificationHelper.ACTION_IM_OK) {
            MovementAlertCenter.dismiss(context.applicationContext)
        }
    }
}