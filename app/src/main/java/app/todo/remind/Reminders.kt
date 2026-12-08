package app.todo.remind

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import app.todo.MainActivity
import app.todo.R
import app.todo.TodoApp

object Reminders {
    private const val channelId = "due"
    private const val idsKey = "ids"

    fun reschedule(context: Context) {
        val app = context.applicationContext as TodoApp
        val plans = app.store.reminderPlans()
        val prefs = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        val previous = prefs.getStringSet(idsKey, emptySet()).orEmpty().toSet()
        val manager = context.getSystemService(AlarmManager::class.java)
        val nextIds = plans.map { it.id.toString() }.toSet()
        for (old in previous - nextIds) {
            old.toLongOrNull()?.let { manager.cancel(broadcast(context, it, 0L)) }
        }
        val exact = canExact(context)
        for (plan in plans) {
            val pending = broadcast(context, plan.id, plan.atMillis)
            val open = activity(context, plan.id)
            try {
                if (exact) {
                    manager.setAlarmClock(AlarmManager.AlarmClockInfo(plan.atMillis, open), pending)
                } else {
                    manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, plan.atMillis, pending)
                }
            } catch (_: SecurityException) {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, plan.atMillis, pending)
            }
        }
        prefs.edit().putStringSet(idsKey, HashSet(nextIds)).apply()
    }

    fun show(context: Context, id: Long, title: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(channelId) == null) {
            val channel = NotificationChannel(channelId, "到点", NotificationManager.IMPORTANCE_HIGH)
            channel.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            manager.createNotificationChannel(channel)
        }
        val notification = Notification.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_check)
            .setContentTitle(title)
            .setContentText("到点了")
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(activity(context, id))
            .build()
        manager.notify(id.toInt(), notification)
    }

    private fun canExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        return context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }

    private fun broadcast(context: Context, id: Long, at: Long): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_ID, id)
            putExtra(ReminderReceiver.EXTRA_AT, at)
        }
        return PendingIntent.getBroadcast(
            context,
            id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun activity(context: Context, id: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_TODAY, true)
        }
        return PendingIntent.getActivity(
            context,
            id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
