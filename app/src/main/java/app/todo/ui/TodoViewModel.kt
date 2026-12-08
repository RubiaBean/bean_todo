package app.todo.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.todo.TodoApp
import app.todo.data.CycleStore
import app.todo.data.TodoStore
import app.todo.model.Category
import app.todo.model.CycleSettings
import app.todo.model.OnceMove
import app.todo.model.Repeat
import app.todo.model.endPeriod
import app.todo.model.moveTarget
import app.todo.model.startPeriod
import app.todo.model.togglePeriodDay
import app.todo.parse.InputParser
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class TodoViewModel(app: Application) : AndroidViewModel(app) {
    private val store: TodoStore = (app as TodoApp).store
    private val cycle: CycleStore = (app as TodoApp).cycle
    private var returnScreen: Screen = Screen.Today

    val today = store.today
    val upcoming = store.upcoming
    val history = store.history
    val periods = cycle.periods

    var cycleSettings by mutableStateOf(cycle.settings())
        private set

    var completedExpanded by mutableStateOf(false)
        private set
    var pinnedCompletedId by mutableStateOf<Long?>(null)
        private set
    var notice by mutableStateOf<String?>(null)
        private set
    var screen by mutableStateOf<Screen>(Screen.Today)
        private set
    var draft by mutableStateOf("")
    var query by mutableStateOf("")
    var chip by mutableStateOf(Repeat.ONCE)
    var onNeedsNotify: (() -> Unit)? = null

    val backLabel: String
        get() = when (returnScreen) {
            Screen.Upcoming -> "稍后"
            Screen.History -> "历史"
            else -> "今天"
        }

    fun setExpanded(expanded: Boolean) {
        completedExpanded = expanded
        if (!expanded) pinnedCompletedId = null
    }

    fun add(raw: String, chip: Repeat) {
        val today = LocalDate.now()
        val parsed = InputParser.parse(raw, today, chip) ?: return
        store.insert(parsed)
        notice = InputParser.placement(parsed, today)
        draft = ""
        if (parsed.minutes != null) onNeedsNotify?.invoke()
    }

    fun toggle(id: Long) {
        val done = store.toggle(id)
        pinnedCompletedId = if (done) id else pinnedCompletedId.takeUnless { it == id }
    }

    fun openToday() {
        screen = Screen.Today
    }

    fun openUpcoming() {
        screen = Screen.Upcoming
    }

    fun openHistory() {
        screen = Screen.History
    }

    fun openCycle() {
        screen = Screen.Cycle
        if (cycle.periods.value.isNotEmpty()) onNeedsNotify?.invoke()
    }

    fun startPeriod() {
        cycle.replace(startPeriod(cycle.periods.value, LocalDate.now()))
        onNeedsNotify?.invoke()
    }

    fun endPeriod() {
        cycle.replace(endPeriod(cycle.periods.value, LocalDate.now()))
        onNeedsNotify?.invoke()
    }

    fun togglePeriod(day: LocalDate) {
        cycle.replace(togglePeriodDay(cycle.periods.value, day, LocalDate.now()))
        onNeedsNotify?.invoke()
    }

    fun updateCycleLength(days: Int) = updateCycle(cycleSettings.copy(cycleLength = days))

    fun updatePeriodLength(days: Int) = updateCycle(cycleSettings.copy(periodLength = days))

    fun updateRemindDays(days: Int) = updateCycle(cycleSettings.copy(remindDaysBefore = days))

    fun updateRemindMinutes(minutes: Int) = updateCycle(cycleSettings.copy(remindMinutes = minutes))

    fun updateOvulationRemind(enabled: Boolean) = updateCycle(cycleSettings.copy(ovulationRemind = enabled))

    private fun updateCycle(settings: CycleSettings) {
        cycleSettings = settings
        cycle.setSettings(settings)
        onNeedsNotify?.invoke()
    }

    fun clearToday() {
        val bundle = today.value
        store.deleteAll(bundle.open.map { it.id } + bundle.completed.map { it.id })
        pinnedCompletedId = null
    }

    fun clearUpcoming() {
        store.deleteAll(upcoming.value.items.map { it.id })
    }

    fun reopenHistory(id: Long, occurrence: String) {
        store.uncomplete(id, occurrence)
        if (pinnedCompletedId == id) pinnedCompletedId = null
    }

    fun openDetail(id: Long) {
        if (screen !is Screen.Detail) returnScreen = screen
        screen = Screen.Detail(id)
    }

    fun back() {
        screen = if (screen is Screen.Detail) returnScreen else Screen.Today
    }

    fun showToday() {
        screen = Screen.Today
    }

    fun updateTitle(id: Long, title: String) = store.updateTitle(id, title)

    fun updateNotes(id: Long, notes: String) = store.updateNotes(id, notes)

    fun updateRepeat(id: Long, repeat: Repeat) = store.updateRepeat(id, repeat)

    fun updateDueDate(id: Long, dueDate: LocalDate?) = store.updateDueDate(id, dueDate)

    fun updateMonthDay(id: Long, month: Int, day: Int) = store.updateMonthDay(id, month, day)

    fun updateMinutes(id: Long, minutes: Int?) {
        store.updateMinutes(id, minutes)
        if (minutes != null) onNeedsNotify?.invoke()
    }

    fun updateCategory(id: Long, category: Category?) = store.updateCategory(id, category)

    fun updateWeekdays(id: Long, weekdays: Int) = store.updateWeekdays(id, weekdays)

    fun updateWidgetLead(id: Long, leadMinutes: Int?) = store.updateWidgetLead(id, leadMinutes)

    fun updateApp(id: Long, packageName: String?) = store.updateApp(id, packageName)

    fun addImages(id: Long, uris: List<Uri>) {
        viewModelScope.launch(Dispatchers.IO) {
            store.addImages(id, uris)
        }
    }

    fun removeImage(id: Long, path: String) = store.removeImage(id, path)

    fun importShared(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        screen = Screen.Today
        val today = LocalDate.now()
        val parsed = InputParser.parse(text, today, Repeat.ONCE)
        if (parsed == null) {
            draft = text
            return
        }
        store.insert(parsed)
        notice = InputParser.placement(parsed, today)
        draft = ""
        if (parsed.minutes != null) onNeedsNotify?.invoke()
    }

    fun moveOnce(id: Long, move: OnceMove) {
        val item = (today.value.open + today.value.completed + upcoming.value.items)
            .firstOrNull { it.id == id } ?: return
        if (item.repeat != Repeat.ONCE) return
        val (due, minutes) = moveTarget(LocalDate.now(), move)
        if (minutes == null) {
            store.updateDueDate(id, due)
        } else {
            store.updateOnce(id, due, minutes)
            onNeedsNotify?.invoke()
        }
    }

    fun delete(id: Long) {
        val fromDetail = screen is Screen.Detail
        store.delete(id)
        if (pinnedCompletedId == id) pinnedCompletedId = null
        if (fromDetail) screen = returnScreen
    }

    sealed interface Screen {
        data object Today : Screen
        data object Upcoming : Screen
        data object History : Screen
        data object Cycle : Screen
        data class Detail(val id: Long) : Screen
    }
}
