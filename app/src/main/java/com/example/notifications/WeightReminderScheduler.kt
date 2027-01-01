package com.example.notifications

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
import com.example.data.DateKeys
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.random.Random

enum class WeightReminderWindow(
    val id: String,
    val label: String,
    val startHour: Int,
    val endHour: Int,
) {
    MORNING("morning", "Morning (7–11 AM)", 7, 11),
    DAYTIME("daytime", "Daytime (8 AM–8 PM)", 8, 20),
    EVENING("evening", "Evening (5–9 PM)", 17, 21),
    ANYTIME("anytime", "All Day (7 AM–10 PM)", 7, 22);

    companion object {
        fun fromId(id: String?): WeightReminderWindow =
            entries.firstOrNull { it.id == id } ?: DAYTIME
    }
}

data class WeightReminderState(
    val enabled: Boolean,
    val window: WeightReminderWindow,
    val nextTriggerMs: Long,
)

object WeightReminderScheduler {

    const val ACTION_WEIGHT_REMINDER = "com.example.ACTION_WEIGHT_REMINDER"
    const val EXTRA_OPEN_WEIGHT_LOG = "extra_open_weight_log"
    private const val CHANNEL_ID = "weight_check_in_channel"
    private const val PREFS_NAME = "calora_weight_reminder_prefs"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_WINDOW_ID = "window_id"
    private const val KEY_NEXT_TRIGGER_MS = "next_trigger_ms"
    private const val KEY_LAST_LOGGED_DATE = "last_logged_date_key"
    private const val REQUEST_CODE_ALARM = 4107
    private const val REQUEST_CODE_OPEN_APP = 4108
    private const val NOTIFICATION_ID = 4109

    private val NUDGE_TITLES = listOf(
        "Quick weight check-in",
        "Time to step on the scale",
        "Keep your weight trend sharp",
        "Daily check-in: log your weight",
    )

    private val NUDGE_MESSAGES = listOf(
        "Takes 5 seconds—log today's weight to track your daily, weekly, and monthly trend.",
        "Tap to record your weight right now and see how your progress is moving.",
        "Consistency beats perfection! Drop in today's weight to keep your chart up to date.",
        "How's the scale looking today? Tap to update your weight and BMI.",
    )

    fun readState(context: Context): WeightReminderState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return WeightReminderState(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            window = WeightReminderWindow.fromId(prefs.getString(KEY_WINDOW_ID, WeightReminderWindow.DAYTIME.id)),
            nextTriggerMs = prefs.getLong(KEY_NEXT_TRIGGER_MS, 0L),
        )
    }

    fun markWeightLoggedToday(context: Context, dateKey: String) {
        if (dateKey != DateKeys.todayKey()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LAST_LOGGED_DATE, dateKey).apply()
        if (prefs.getBoolean(KEY_ENABLED, false)) {
            // If today's nudge was still pending later today, push it to a random time tomorrow!
            val nextMs = prefs.getLong(KEY_NEXT_TRIGGER_MS, 0L)
            if (nextMs > System.currentTimeMillis() && isSameDay(nextMs, System.currentTimeMillis())) {
                scheduleNextRandomReminder(context, forceTomorrow = true)
            }
        }
    }

    fun setEnabled(
        context: Context,
        enabled: Boolean,
        window: WeightReminderWindow = readState(context).window,
    ): WeightReminderState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putString(KEY_WINDOW_ID, window.id)
            .apply()
        if (enabled) {
            ensureNotificationChannel(context)
            scheduleNextRandomReminder(context, forceTomorrow = false)
        } else {
            cancelReminder(context)
            prefs.edit().putLong(KEY_NEXT_TRIGGER_MS, 0L).apply()
        }
        return readState(context)
    }

    fun setWindow(context: Context, window: WeightReminderWindow): WeightReminderState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_WINDOW_ID, window.id).apply()
        if (prefs.getBoolean(KEY_ENABLED, false)) {
            scheduleNextRandomReminder(context, forceTomorrow = false)
        }
        return readState(context)
    }

    fun hasLoggedToday(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_LAST_LOGGED_DATE, null) == DateKeys.todayKey()
    }

    fun scheduleNextRandomReminder(context: Context, forceTomorrow: Boolean = false): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val window = WeightReminderWindow.fromId(prefs.getString(KEY_WINDOW_ID, WeightReminderWindow.DAYTIME.id))
        val alreadyLoggedToday = hasLoggedToday(context)

        val now = Calendar.getInstance()
        val windowStartMinutes = window.startHour * 60
        val windowEndMinutes = window.endHour * 60
        val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)

        val targetDay = Calendar.getInstance().apply {
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val canScheduleToday = !forceTomorrow && !alreadyLoggedToday && (nowMinutes + 15) < windowEndMinutes
        val chosenMinutes = if (canScheduleToday) {
            val minMin = maxOf(windowStartMinutes, nowMinutes + 15)
            Random.nextInt(minMin, windowEndMinutes.coerceAtLeast(minMin + 1))
        } else {
            targetDay.add(Calendar.DAY_OF_YEAR, 1)
            Random.nextInt(windowStartMinutes, windowEndMinutes.coerceAtLeast(windowStartMinutes + 1))
        }

        targetDay.set(Calendar.HOUR_OF_DAY, chosenMinutes / 60)
        targetDay.set(Calendar.MINUTE, chosenMinutes % 60)
        val triggerMs = targetDay.timeInMillis

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildAlarmPendingIntent(context)
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pendingIntent)

        prefs.edit().putLong(KEY_NEXT_TRIGGER_MS, triggerMs).apply()
        return triggerMs
    }

    fun cancelReminder(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(buildAlarmPendingIntent(context))
    }

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Daily Weight Check-in",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Friendly reminders at random times to log your daily weight."
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showNudgeNotification(context: Context) {
        if (!canPostNotifications(context)) return
        ensureNotificationChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_WEIGHT_LOG, true)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_APP,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = NUDGE_TITLES.random()
        val message = NUDGE_MESSAGES.random()

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }

    fun formatNextReminderLabel(triggerMs: Long): String {
        if (triggerMs <= 0L) return "Not scheduled"
        val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
        val dayFmt = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
        val nowMs = System.currentTimeMillis()
        val tomorrowMs = nowMs + 86_400_000L
        val dayPrefix = when {
            isSameDay(triggerMs, nowMs) -> "Today"
            isSameDay(triggerMs, tomorrowMs) -> "Tomorrow"
            else -> dayFmt.format(Date(triggerMs))
        }
        return "$dayPrefix at ${timeFmt.format(Date(triggerMs))}"
    }

    private fun buildAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, WeightReminderReceiver::class.java).apply {
            action = ACTION_WEIGHT_REMINDER
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun isSameDay(msA: Long, msB: Long): Boolean {
        val a = Calendar.getInstance().apply { timeInMillis = msA }
        val b = Calendar.getInstance().apply { timeInMillis = msB }
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }
}
