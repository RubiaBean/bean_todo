package app.todo.remind

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import app.todo.MainActivity
import app.todo.R
import app.todo.TodoApp
import java.time.LocalDateTime

object Reminders {
    private const val channelId = "due"
    private const val idsKey = "ids"

    fun reschedule(context: Context, minTime: LocalDateTime = LocalDateTime.now()) {
        val app = context.applicationContext as TodoApp
        val plans = app.store.reminderPlans(minTime)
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
            scheduleExactOrIdle(manager, exact, plan.atMillis, pending)
        }
        prefs.edit().putStringSet(idsKey, HashSet(nextIds)).apply()
    }

    fun scheduleSnooze(context: Context, id: Long, title: String, delayMinutes: Long = 15L) {
        val at = System.currentTimeMillis() + delayMinutes * 60_000L
        val manager = context.getSystemService(AlarmManager::class.java)
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_ID, id)
            putExtra(ReminderReceiver.EXTRA_AT, at)
            putExtra(ReminderReceiver.EXTRA_SNOOZE, true)
            putExtra(ReminderReceiver.EXTRA_TITLE, title)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            id.toInt() xor 0x20000000,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        scheduleExactOrIdle(manager, canExact(context), at, pending)
    }

    fun cancelForTodo(context: Context, id: Long) {
        context.getSystemService(NotificationManager::class.java).cancel(id.toInt())
        val manager = context.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            id.toInt() xor 0x20000000,
            Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pending != null) {
            manager.cancel(pending)
            pending.cancel()
        }
    }

    private fun scheduleExactOrIdle(
        manager: AlarmManager,
        exact: Boolean,
        atMillis: Long,
        pending: PendingIntent,
    ) {
        try {
            if (exact) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
            }
        } catch (_: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
        }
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
            val channel = NotificationChannel(channelId, "到点", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "待办到点提醒"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
        val completeAction = Notification.Action.Builder(
            null as Icon?,
            "完成",
            actionIntent(context, ReminderActionReceiver.ACTION_COMPLETE, id, title, id.toInt() xor 0x10000000),
        ).build()
        val snoozeAction = Notification.Action.Builder(
            null as Icon?,
            "15分钟后",
            actionIntent(context, ReminderActionReceiver.ACTION_SNOOZE, id, title, id.toInt() xor 0x30000000),
        ).build()
        val notification = Notification.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_check)
            .setContentTitle(title)
            .setContentText("到点了")
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(activity(context, id))
            .addAction(completeAction)
            .addAction(snoozeAction)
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

    private fun actionIntent(
        context: Context,
        action: String,
        id: Long,
        title: String,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            this.action = action
            putExtra(ReminderActionReceiver.EXTRA_ID, id)
            putExtra(ReminderActionReceiver.EXTRA_TITLE, title)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun activity(context: Context, id: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_TODO_ID, id)
        }
        return PendingIntent.getActivity(
            context,
            id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
