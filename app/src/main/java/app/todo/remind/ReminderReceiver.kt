package app.todo.remind

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.todo.TodoApp
import app.todo.widget.DayRollover
import kotlin.concurrent.thread

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        val at = intent.getLongExtra(EXTRA_AT, 0L)
        if (id < 0) return
        val pending = goAsync()
        thread(name = "reminder") {
            try {
                val store = (context.applicationContext as TodoApp).store
                val title = store.claimReminder(id, at)
                if (title != null) Reminders.show(context, id, title)
                Reminders.reschedule(context)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_AT = "at"
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminders.reschedule(context)
        CycleReminders.reschedule(context)
        val app = context.applicationContext as TodoApp
        app.store.refresh()
        DayRollover.schedule(app)
    }
}
