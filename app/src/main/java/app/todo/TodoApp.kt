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
import app.todo.remind.CycleReminders
import app.todo.remind.Reminders
import app.todo.widget.DayRollover
import app.todo.widget.TodayWidget
import java.util.concurrent.Executors

class TodoApp : Application() {
    lateinit var store: TodoStore
        private set
    lateinit var cycle: CycleStore
        private set
    private val alarmExecutor = Executors.newSingleThreadExecutor {
        Thread(it, "todo-alarms").apply { isDaemon = true }
    }
    private val widgetExecutor = Executors.newSingleThreadExecutor {
        Thread(it, "todo-widgets").apply { isDaemon = true }
    }
    private var lastNightModeMask: Int = -1

    override fun onCreate() {
        super.onCreate()
        lastNightModeMask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        store = TodoStore(this)
        cycle = CycleStore(this)
        store.addListener { change ->
            if (change.widget) refreshWidgets()
            if (change.alarms) {
                rescheduleAlarms(change.dismissedIds)
            } else if (change.dismissedIds.isNotEmpty()) {
                alarmExecutor.execute {
                    change.dismissedIds.forEach { id ->
                        runCatching { Reminders.cancelForTodo(this, id) }
                    }
                }
            }
        }
        cycle.addListener {
            remindCycle()
        }
        alarmExecutor.execute {
            runCatching { Reminders.reschedule(this) }
            runCatching { CycleReminders.reschedule(this) }
            runCatching { DayRollover.schedule(this) }
        }
        val timeTick = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                store.refreshIfTickChanged()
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
                val nightMask = newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK
                if (nightMask != lastNightModeMask) {
                    lastNightModeMask = nightMask
                    refreshWidgets()
                }
            }

            override fun onLowMemory() = Unit
        })
    }

    fun refreshWidgets() {
        widgetExecutor.execute {
            runCatching { TodayWidget.updateAll(this) }
        }
    }

    fun runWidgetWork(block: () -> Unit) {
        widgetExecutor.execute(block)
    }

    fun rescheduleAlarms(dismissedIds: Set<Long> = emptySet()) {
        alarmExecutor.execute {
            dismissedIds.forEach { id ->
                runCatching { Reminders.cancelForTodo(this, id) }
            }
            runCatching { Reminders.reschedule(this) }
            runCatching { DayRollover.schedule(this) }
        }
    }

    fun remindCycle() {
        alarmExecutor.execute {
            runCatching { CycleReminders.reschedule(this) }
        }
    }
}
