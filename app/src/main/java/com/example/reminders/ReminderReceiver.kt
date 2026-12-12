package com.example.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val scheduler = ReminderScheduler(context)
        scheduler.ensureNotificationChannel()
        val profileName = intent.getStringExtra(ReminderScheduler.EXTRA_PROFILE_NAME) ?: "All Household"
        val label = intent.getStringExtra(ReminderScheduler.EXTRA_LABEL) ?: "Daily Blood Pressure Check"
        val notificationId = intent.getIntExtra(ReminderScheduler.EXTRA_NOTIFICATION_ID, 1001)
        ReminderScheduler.showNotification(
            context = context,
            notificationId = notificationId,
            profileName = profileName,
            label = label
        )
    }
}
