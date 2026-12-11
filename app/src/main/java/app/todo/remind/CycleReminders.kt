package app.todo.remind

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import app.todo.MainActivity
import app.todo.R
import app.todo.TodoApp
import app.todo.model.matchingCycleAlarm
import app.todo.model.nextCycleAlarm
import app.todo.model.projectCycle
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.concurrent.thread

object CycleReminders {
    private const val channelId = "cycle"
    private const val requestCode = 0x43594301

    fun reschedule(context: Context, minTime: LocalDateTime = LocalDateTime.now()) {
        val app = context.applicationContext as TodoApp
        val settings = app.cycle.settings()
        val projection = projectCycle(app.cycle.periodsSnapshot(), settings, minTime.toLocalDate())
        val next = nextCycleAlarm(projection, settings, minTime)
        val manager = context.getSystemService(AlarmManager::class.java)
        val pending = broadcast(context, next?.at?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli() ?: 0L)
        if (next == null) {
            manager.cancel(pending)
            return
        }
        val at = next.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        try {
            if (canExact(context)) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            }
        } catch (_: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    fun show(context: Context, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(channelId) == null) {
            val channel = NotificationChannel(channelId, "经期", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "经期与排卵日提醒"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
        val notification = Notification.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_cycle)
            .setContentTitle("经期提醒")
            .setContentText(text)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(activity(context))
            .build()
        manager.notify(requestCode, notification)
    }

    private fun canExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        return context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }

    private fun broadcast(context: Context, at: Long): PendingIntent {
        val intent = Intent(context, CycleReceiver::class.java).apply {
            putExtra(CycleReceiver.EXTRA_AT, at)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun activity(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_CYCLE, true)
        }
        return PendingIntent.getActivity(
            context,
            requestCode + 1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

class CycleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val at = intent.getLongExtra(EXTRA_AT, 0L)
        if (at <= 0L) return
        val pending = goAsync()
        thread(name = "cycle") {
            try {
                val app = context.applicationContext as TodoApp
                val fired = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDateTime()
                val now = LocalDateTime.now()
                val stale = kotlin.math.abs(System.currentTimeMillis() - at) > 120 * 60_000L
                if (!stale) {
                    val settings = app.cycle.settings()
                    val projection = projectCycle(app.cycle.periodsSnapshot(), settings, fired.toLocalDate())
                    val alarm = matchingCycleAlarm(projection, settings, fired)
                    if (alarm != null) CycleReminders.show(context, alarm.text)
                }
                val floor = if (now.isAfter(fired.plusSeconds(1))) now else fired.plusSeconds(1)
                CycleReminders.reschedule(context, floor)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_AT = "at"
    }
}
