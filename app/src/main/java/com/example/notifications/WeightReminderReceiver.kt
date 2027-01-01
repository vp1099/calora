package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class WeightReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val state = WeightReminderScheduler.readState(context)
        if (!state.enabled) return

        when (action) {
            WeightReminderScheduler.ACTION_WEIGHT_REMINDER -> {
                if (!WeightReminderScheduler.hasLoggedToday(context)) {
                    WeightReminderScheduler.showNudgeNotification(context)
                }
                // Always pick a fresh random time for tomorrow
                WeightReminderScheduler.scheduleNextRandomReminder(context, forceTomorrow = true)
            }

            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                WeightReminderScheduler.scheduleNextRandomReminder(context, forceTomorrow = false)
            }
        }
    }
}
