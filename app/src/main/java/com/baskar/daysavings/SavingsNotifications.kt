package com.baskar.daysavings

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

private const val CHANNEL_ID = "savings365_reminders"
private const val ACTION_START = "com.baskar.daysavings.CHALLENGE_START"
private const val ACTION_REMINDER = "com.baskar.daysavings.SAVINGS_REMINDER"

fun scheduleSavingsNotifications(context: Context, startDate: LocalDate?, startTime: String) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val startIntent = PendingIntent.getBroadcast(
        context, 3651, Intent(context, SavingsReminderReceiver::class.java).setAction(ACTION_START),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val repeatIntent = PendingIntent.getBroadcast(
        context, 3652, Intent(context, SavingsReminderReceiver::class.java).setAction(ACTION_REMINDER),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    alarmManager.cancel(startIntent)
    alarmManager.cancel(repeatIntent)
    if (startDate == null) return

    val startAt = try { LocalDateTime.of(startDate, LocalTime.parse(startTime)) } catch (_: Exception) {
        LocalDateTime.of(startDate, LocalTime.of(9, 0))
    }
    val startMillis = startAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val now = System.currentTimeMillis()
    if (startMillis > now) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, startMillis, startIntent)
        else alarmManager.set(AlarmManager.RTC_WAKEUP, startMillis, startIntent)
    }
    val firstReminder = maxOf(startMillis, now) + AlarmManager.INTERVAL_HOUR * 3
    alarmManager.setInexactRepeating(
        AlarmManager.RTC_WAKEUP, firstReminder, AlarmManager.INTERVAL_HOUR * 3, repeatIntent
    )
}

class SavingsReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val prefs = context.getSharedPreferences("savings365", Context.MODE_PRIVATE)
        val dateText = prefs.getString("start", null) ?: return
        val timeText = prefs.getString("startTime", "09:00") ?: "09:00"
        val startAt = try { LocalDateTime.of(LocalDate.parse(dateText), LocalTime.parse(timeText)) } catch (_: Exception) { return }
        val now = LocalDateTime.now()
        if (now.isBefore(startAt)) return

        if (intent?.action == ACTION_REMINDER && now.isAfter(startAt.plusDays(365))) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val repeatIntent = PendingIntent.getBroadcast(
                context, 3652, Intent(context, SavingsReminderReceiver::class.java).setAction(ACTION_REMINDER),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(repeatIntent)
            return
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Savings reminders", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val isStart = intent?.action == ACTION_START
        val title = if (isStart) "Your Savings Challenge Starts Now!" else "3-hour Savings Reminder"
        val message = if (isStart) {
            "Your 365 Days Savings challenge is starting now. Day 1 begins today!"
        } else {
            "Take a moment to save today's target and update your 365 Days Savings challenge."
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(context, CHANNEL_ID) else Notification.Builder(context)
        val notification = builder
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(Notification.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .build()
        manager.notify(if (isStart) 3651 else 3652, notification)
    }
}

class SavingsBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            val prefs = context.getSharedPreferences("savings365", Context.MODE_PRIVATE)
            val date = prefs.getString("start", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val time = prefs.getString("startTime", "09:00") ?: "09:00"
            scheduleSavingsNotifications(context, date, time)
        }
    }
}
