package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.BellioConfig
import com.example.model.BellioI18n
import com.example.model.ReminderItem
import java.util.Calendar

object ReminderScheduler {
    private const val TAG = "BellioReminders"
    private const val PREFS_NAME = "bellio_alarm_prefs"
    private const val KEY_SCHEDULED_CODES = "scheduled_reminder_codes"

    const val CHANNEL_ID = "bellio_reminders"
    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_EMOJI = "extra_emoji"
    const val EXTRA_TIME = "extra_time"
    const val EXTRA_LANG = "extra_lang"
    const val EXTRA_TRIGGER_MS = "extra_trigger_ms"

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

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarmManager.canScheduleExactAlarms()
    }

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notification_channel_desc)
                    enableVibration(true)
                    enableLights(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun postNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String
    ): Boolean {
        ensureNotificationChannel(context)
        if (!hasNotificationPermission(context)) return false

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_bell)
            .setColor(0xFFF5821F.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Missing notification permission", e)
            false
        }
    }

    fun postTestNotification(context: Context, lang: String): Boolean {
        val ui = BellioI18n.of(lang).ui
        return postNotification(
            context = context,
            notificationId = "bellio_test_notification".hashCode(),
            title = "🔔 ${ui.testNotifTitle}",
            body = ui.testNotifBody
        )
    }

    fun syncReminders(
        context: Context,
        config: BellioConfig,
        nowMs: Long = System.currentTimeMillis(),
        minLeadMs: Long = 1_000L
    ) {
        ensureNotificationChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val previousCodes = prefs.getStringSet(KEY_SCHEDULED_CODES, emptySet())
            ?.mapNotNull { it.toIntOrNull() }
            ?.toSet()
            ?: emptySet()

        val scheduledCodes = mutableSetOf<Int>()
        val useExact = canScheduleExactAlarms(context)

        config.reminders.forEach { reminder ->
            val requestCode = reminder.id.hashCode()
            if (!reminder.enabled || reminder.days.isEmpty()) {
                cancelAlarm(context, alarmManager, requestCode)
                return@forEach
            }
            val nextTriggerMs = computeNextTriggerMillis(reminder, nowMs, minLeadMs)
            if (nextTriggerMs == null) {
                cancelAlarm(context, alarmManager, requestCode)
                return@forEach
            }

            val intent = Intent(context, BellioReminderReceiver::class.java).apply {
                putExtra(EXTRA_REMINDER_ID, reminder.id)
                putExtra(EXTRA_TITLE, reminder.title)
                putExtra(EXTRA_EMOJI, reminder.emoji)
                putExtra(EXTRA_TIME, reminder.time)
                putExtra(EXTRA_LANG, config.lang)
                putExtra(EXTRA_TRIGGER_MS, nextTriggerMs)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            try {
                if (useExact) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTriggerMs, pi)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTriggerMs, pi)
                }
                scheduledCodes.add(requestCode)
            } catch (e: SecurityException) {
                Log.w(TAG, "Exact alarm denied, falling back to inexact allowWhileIdle", e)
                try {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTriggerMs, pi)
                    scheduledCodes.add(requestCode)
                } catch (inner: SecurityException) {
                    Log.w(TAG, "Unable to schedule alarm for reminder ${reminder.id}", inner)
                }
            }
        }

        // Cancel any previously scheduled reminders (including deleted custom or default IDs)
        val legacyDefaults = setOf("bus-morning".hashCode(), "cafeteria-open".hashCode())
        (previousCodes + legacyDefaults).forEach { oldCode ->
            if (oldCode !in scheduledCodes) {
                cancelAlarm(context, alarmManager, oldCode)
            }
        }

        prefs.edit()
            .putStringSet(KEY_SCHEDULED_CODES, scheduledCodes.map { it.toString() }.toSet())
            .apply()
    }

    fun computeNextTriggerMillis(
        reminder: ReminderItem,
        nowMs: Long,
        minLeadMs: Long = 1_000L
    ): Long? {
        if (!reminder.enabled || reminder.days.isEmpty()) return null
        val parts = reminder.time.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: return null

        val allowedDays = reminder.days.map { it.toInt() }.toSet()
        for (offset in 0..7) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMs
                add(Calendar.DAY_OF_YEAR, offset)
                set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                set(Calendar.MINUTE, minute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val jsDow = cal.get(Calendar.DAY_OF_WEEK) - 1 // 0=Sun..6=Sat
            if (jsDow in allowedDays && cal.timeInMillis > nowMs + minLeadMs) {
                return cal.timeInMillis
            }
        }
        return null
    }

    private fun cancelAlarm(context: Context, alarmManager: AlarmManager, requestCode: Int) {
        val intent = Intent(context, BellioReminderReceiver::class.java)
        val existing = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            alarmManager.cancel(existing)
            existing.cancel()
        }
    }
}
