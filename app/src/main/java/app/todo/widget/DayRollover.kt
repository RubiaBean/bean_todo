package app.todo.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import app.todo.TodoApp
import java.time.LocalDateTime

fun nextDayRollover(now: LocalDateTime): LocalDateTime {
    val todayAt = now.toLocalDate().atTime(0, 0, 5)
    return if (now.isBefore(todayAt)) todayAt else todayAt.plusDays(1)
}

data class WidgetClock(val minutes: Int, val leadMinutes: Int?)

fun nextWidgetRefresh(clocks: List<WidgetClock>, now: LocalDateTime): LocalDateTime {
    var next = nextDayRollover(now)
    val today = now.toLocalDate()
    for (clock in clocks) {
        val lead = (clock.leadMinutes ?: 60).coerceAtLeast(0)
        val reveal = clock.minutes - lead
        if (reveal <= 0) continue
        val at = today.atTime(reveal / 60, reveal % 60, 5)
        if (at.isAfter(now) && at.isBefore(next)) next = at
    }
    return next
}

object DayRollover {
    private const val requestCode = 0x44415901

    fun schedule(context: Context) {
        val app = context.applicationContext as TodoApp
        val clocks = app.store.peekToday().open.mapNotNull { item ->
            item.minutes?.let { WidgetClock(it, item.widgetLeadMinutes) }
        }
        val at = nextWidgetRefresh(clocks, LocalDateTime.now())
            .atZone(java.time.ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val manager = context.getSystemService(AlarmManager::class.java)
        val pending = pending(context)
        try {
            if (Build.VERSION.SDK_INT >= 31 && !manager.canScheduleExactAlarms()) {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            } else {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            }
        } catch (_: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    private fun pending(context: Context): PendingIntent {
        val intent = Intent(context, DayRolloverReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

class DayRolloverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        kotlin.concurrent.thread(name = "day-rollover") {
            try {
                val app = context.applicationContext as TodoApp
                app.store.refreshBlocking()
                app.remindCycle()
                TodayWidget.updateAll(app)
                DayRollover.schedule(app)
            } finally {
                pending.finish()
            }
        }
    }
}
