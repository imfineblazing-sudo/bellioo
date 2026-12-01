package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.LocalConfigCache
import com.example.model.BellioI18n
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BellioReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_ID) ?: "bellio"
        val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE) ?: "Bellio"
        val emoji = intent.getStringExtra(ReminderScheduler.EXTRA_EMOJI) ?: "🔔"
        val time = intent.getStringExtra(ReminderScheduler.EXTRA_TIME) ?: ""
        val lang = intent.getStringExtra(ReminderScheduler.EXTRA_LANG) ?: "uk"
        val scheduledTriggerMs = intent.getLongExtra(ReminderScheduler.EXTRA_TRIGGER_MS, 0L)

        val dict = BellioI18n.of(lang)
        ReminderScheduler.postNotification(
            context = context,
            notificationId = reminderId.hashCode(),
            title = "$emoji $title".trim(),
            body = dict.ui.notifBody.replace("{time}", time)
        )

        // Reschedule the next occurrence from local cache, advancing past this trigger window
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val cfg = LocalConfigCache(context.applicationContext).load()
                val referenceNowMs = maxOf(System.currentTimeMillis(), scheduledTriggerMs)
                ReminderScheduler.syncReminders(
                    context = context.applicationContext,
                    config = cfg,
                    nowMs = referenceNowMs,
                    minLeadMs = 65_000L
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
