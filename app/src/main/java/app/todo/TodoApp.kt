package app.todo

import android.app.Application
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Build
import app.todo.data.CycleStore
import app.todo.data.TodoStore
import app.todo.widget.DayRollover
import app.todo.widget.TodayWidget

class TodoApp : Application() {
    lateinit var store: TodoStore
        private set
    lateinit var cycle: CycleStore
        private set

    override fun onCreate() {
        super.onCreate()
        store = TodoStore(this)
        cycle = CycleStore(this)
        store.addListener {
            TodayWidget.updateAll(this)
            runCatching { app.todo.remind.Reminders.reschedule(this) }
            runCatching { DayRollover.schedule(this) }
        }
        cycle.addListener {
            runCatching { app.todo.remind.CycleReminders.reschedule(this) }
        }
        runCatching { app.todo.remind.Reminders.reschedule(this) }
        runCatching { app.todo.remind.CycleReminders.reschedule(this) }
        runCatching { DayRollover.schedule(this) }
        val timeTick = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                store.refresh()
            }
        }
        val tickFilter = IntentFilter(Intent.ACTION_TIME_TICK)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(timeTick, tickFilter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(timeTick, tickFilter)
        }
        registerComponentCallbacks(object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                TodayWidget.updateAll(this@TodoApp)
            }

            override fun onLowMemory() = Unit
        })
    }
}
