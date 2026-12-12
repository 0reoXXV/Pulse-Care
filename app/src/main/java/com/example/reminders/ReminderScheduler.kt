package com.example.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.BpReminder
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

class ReminderScheduler(private val context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Daily Blood Pressure Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Daily reminders to log blood pressure readings for household profiles"
                enableVibration(true)
            }
            val manager = appContext.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    fun syncReminders(reminders: List<BpReminder>) {
        ensureNotificationChannel()
        val previouslySynced = loadSavedSchedules()
        val activeCodes = reminders.filter { it.enabled }.map { it.requestCode.toInt() }.toSet()

        // Cancel any previously scheduled alarms that were disabled or deleted
        previouslySynced.forEach { saved ->
            if (saved.requestCode !in activeCodes) {
                cancelAlarm(saved.requestCode)
            }
        }

        // Schedule all enabled reminders and persist snapshot for BootReceiver
        val array = JSONArray()
        reminders.filter { it.enabled }.forEach { reminder ->
            val code = reminder.requestCode.toInt()
            scheduleDailyAlarm(
                requestCode = code,
                hour = reminder.hour.toInt(),
                minute = reminder.minute.toInt(),
                profileName = reminder.profileName,
                label = reminder.label
            )
            array.put(
                JSONObject().apply {
                    put("requestCode", code)
                    put("hour", reminder.hour.toInt())
                    put("minute", reminder.minute.toInt())
                    put("profileName", reminder.profileName)
                    put("label", reminder.label)
                }
            )
        }
        prefs.edit().putString(KEY_SAVED_REMINDERS, array.toString()).apply()
    }

    fun rescheduleSavedReminders() {
        ensureNotificationChannel()
        loadSavedSchedules().forEach { item ->
            scheduleDailyAlarm(
                requestCode = item.requestCode,
                hour = item.hour,
                minute = item.minute,
                profileName = item.profileName,
                label = item.label
            )
        }
    }

    fun scheduleDailyAlarm(
        requestCode: Int,
        hour: Int,
        minute: Int,
        profileName: String,
        label: String,
    ) {
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(requestCode, profileName, label)

        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now.timeInMillis) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            target.timeInMillis,
            AlarmManager.INTERVAL_DAY,
            pendingIntent
        )
    }

    fun cancelAlarm(requestCode: Int) {
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(requestCode, "", "")
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    fun sendTestNotification(profileName: String, label: String): Boolean {
        ensureNotificationChannel()
        return showNotification(
            context = appContext,
            notificationId = 999001,
            profileName = profileName,
            label = label
        )
    }

    private fun buildPendingIntent(
        requestCode: Int,
        profileName: String,
        label: String,
    ): PendingIntent {
        val intent = Intent(appContext, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_PROFILE_NAME, profileName)
            putExtra(EXTRA_LABEL, label)
            putExtra(EXTRA_NOTIFICATION_ID, requestCode)
        }
        return PendingIntent.getBroadcast(
            appContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun loadSavedSchedules(): List<SavedReminderEntry> {
        val raw = prefs.getString(KEY_SAVED_REMINDERS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        SavedReminderEntry(
                            requestCode = obj.optInt("requestCode", 1001),
                            hour = obj.optInt("hour", 8),
                            minute = obj.optInt("minute", 0),
                            profileName = obj.optString("profileName", "All Household"),
                            label = obj.optString("label", "Daily Blood Pressure Check")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private data class SavedReminderEntry(
        val requestCode: Int,
        val hour: Int,
        val minute: Int,
        val profileName: String,
        val label: String,
    )

    companion object {
        const val CHANNEL_ID = "pulsecare_bp_reminders"
        const val EXTRA_PROFILE_NAME = "extra_profile_name"
        const val EXTRA_LABEL = "extra_label"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        private const val PREFS_NAME = "pulsecare_reminders_prefs"
        private const val KEY_SAVED_REMINDERS = "saved_reminders_json"

        fun hasNotificationPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun showNotification(
            context: Context,
            notificationId: Int,
            profileName: String,
            label: String,
        ): Boolean {
            if (!hasNotificationPermission(context)) return false

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val title = if (profileName.equals("All Household", ignoreCase = true)) {
                "Time to check household blood pressure"
            } else {
                "BP check reminder for $profileName"
            }

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText("$label — tap to log today's systolic & diastolic reading.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(contentPendingIntent)
                .build()

            return try {
                NotificationManagerCompat.from(context).notify(notificationId, notification)
                true
            } catch (_: SecurityException) {
                false
            }
        }
    }
}
