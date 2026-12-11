package app.todo.remind

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.todo.TodoApp
import app.todo.widget.DayRollover
import app.todo.widget.TodayWidget
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.concurrent.thread

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        val at = intent.getLongExtra(EXTRA_AT, 0L)
        if (id < 0 || at <= 0L) return
        val snooze = intent.getBooleanExtra(EXTRA_SNOOZE, false)
        val fallbackTitle = intent.getStringExtra(EXTRA_TITLE)
        val pending = goAsync()
        thread(name = "reminder") {
            try {
                val store = (context.applicationContext as TodoApp).store
                if (snooze) {
                    val title = store.claimSnoozeReminder(id)
                    if (title != null) {
                        Reminders.show(context, id, title)
                    }
                } else {
                    val title = store.claimReminder(id, at)
                    if (title != null) Reminders.show(context, id, title)
                    val fired = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDateTime()
                    val now = LocalDateTime.now()
                    val floor = if (now.isAfter(fired.plusMinutes(1))) now else fired.plusMinutes(1)
                    Reminders.reschedule(context, floor)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_AT = "at"
        const val EXTRA_SNOOZE = "snooze"
        const val EXTRA_TITLE = "title"
    }
}

class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        if (id < 0L) return
        val action = intent.action ?: return
        val title = intent.getStringExtra(EXTRA_TITLE)
        val pending = goAsync()
        thread(name = "reminder-action") {
            try {
                val app = context.applicationContext as TodoApp
                app.getSystemService(NotificationManager::class.java).cancel(id.toInt())
                when (action) {
                    ACTION_COMPLETE -> {
                        app.store.completeTodayBlocking(id)
                        TodayWidget.updateAll(app)
                    }
                    ACTION_SNOOZE -> {
                        val label = app.store.claimSnoozeReminder(id) ?: title
                        if (label != null) {
                            Reminders.scheduleSnooze(app, id, label)
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_COMPLETE = "app.todo.action.NOTIFY_COMPLETE"
        const val ACTION_SNOOZE = "app.todo.action.NOTIFY_SNOOZE"
        const val EXTRA_ID = "id"
        const val EXTRA_TITLE = "title"
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in expectedActions) return
        val pending = goAsync()
        thread(name = "boot-refresh") {
            try {
                val app = context.applicationContext as TodoApp
                app.store.refreshBlocking()
                Reminders.reschedule(app)
                CycleReminders.reschedule(app)
                DayRollover.schedule(app)
                TodayWidget.updateAll(app)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val expectedActions = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}
