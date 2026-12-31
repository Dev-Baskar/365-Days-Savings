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
import java.time.ZoneId

private const val CHANNEL_ID = "savings365_reminders"
private const val ACTION_REMINDER = "com.baskar.daysavings.SAVINGS_REMINDER"

fun scheduleSavingsNotifications(context: Context, startDate: LocalDate?) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val repeatIntent = PendingIntent.getBroadcast(
        context, 3652, Intent(context, SavingsReminderReceiver::class.java).setAction(ACTION_REMINDER),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    alarmManager.cancel(repeatIntent)
    if (startDate == null) return

    val startMillis = startDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val now = System.currentTimeMillis()
    val firstReminder = maxOf(startMillis, now) + AlarmManager.INTERVAL_HOUR * 3
    alarmManager.setInexactRepeating(
        AlarmManager.RTC_WAKEUP, firstReminder, AlarmManager.INTERVAL_HOUR * 3, repeatIntent
    )
}

class SavingsReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val prefs = context.getSharedPreferences("savings365", Context.MODE_PRIVATE)
        val dateText = prefs.getString("start", null) ?: return
        val startDate = runCatching { LocalDate.parse(dateText) }.getOrNull() ?: return
        val now = System.currentTimeMillis()
        val startMillis = startDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (now < startMillis) return

        if (now > startMillis + AlarmManager.INTERVAL_DAY * 365) {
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
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Savings reminders", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val message = "Take a moment to save today's target and update your 365 Days Savings challenge."
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, CHANNEL_ID)
        } else {
            Notification.Builder(context)
        }
        val notification = builder
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("3-hour Savings Reminder")
            .setContentText(message)
            .setStyle(Notification.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .build()
        manager.notify(3652, notification)
    }
}

class SavingsBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            val prefs = context.getSharedPreferences("savings365", Context.MODE_PRIVATE)
            val date = prefs.getString("start", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            scheduleSavingsNotifications(context, date)
        }
    }
}
