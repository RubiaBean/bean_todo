package app.todo.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import app.todo.TodoApp
import app.todo.data.CycleStore
import app.todo.data.DeletedTodo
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
import app.todo.remind.NotifyGate
import app.todo.remind.NotifyStatus
import java.time.LocalDate

class TodoViewModel(
    app: Application,
    private val savedState: SavedStateHandle,
) : AndroidViewModel(app) {
    private val store: TodoStore = (app as TodoApp).store
    private val cycle: CycleStore = (app as TodoApp).cycle

    private var returnScreen: Screen = decodeScreen(savedState[KEY_RETURN])
        set(value) {
            field = value
            savedState[KEY_RETURN] = encodeScreen(value)
        }

    val today = store.today
    val upcoming = store.upcoming
    val history = store.history
    val periods = cycle.periods
    val todoLoaded = store.loaded
    val cycleLoaded = cycle.loaded

    var cycleSettings by mutableStateOf(cycle.settings())
        private set

    var completedExpanded by mutableStateOf(false)
        private set
    var pinnedCompletedId by mutableStateOf<Long?>(null)
        private set
    var notice by mutableStateOf<String?>(null)
        private set

    private var _screen by mutableStateOf(decodeScreen(savedState[KEY_SCREEN]))
    var screen: Screen
        get() = _screen
        private set(value) {
            _screen = value
            savedState[KEY_SCREEN] = encodeScreen(value)
        }

    private var _draft by mutableStateOf(savedState[KEY_DRAFT] ?: "")
    var draft: String
        get() = _draft
        set(value) {
            _draft = value
            savedState[KEY_DRAFT] = value
        }

    private var _query by mutableStateOf(savedState[KEY_QUERY] ?: "")
    var query: String
        get() = _query
        set(value) {
            _query = value
            savedState[KEY_QUERY] = value
        }

    private var _chip by mutableStateOf(
        savedState.get<String>(KEY_CHIP)?.let { name ->
            Repeat.entries.firstOrNull { it.name == name }
        } ?: Repeat.ONCE,
    )
    var chip: Repeat
        get() = _chip
        set(value) {
            _chip = value
            savedState[KEY_CHIP] = value.name
        }

    private var _selectedCategory by mutableStateOf(
        savedState.get<String>(KEY_CATEGORY)?.let { name ->
            Category.entries.firstOrNull { it.name == name }
        },
    )
    var selectedCategory: Category?
        get() = _selectedCategory
        set(value) {
            _selectedCategory = value
            savedState[KEY_CATEGORY] = value?.name
        }

    var focusInputTick by mutableIntStateOf(0)
        private set

    var undo by mutableStateOf<UndoState?>(null)
        private set

    var notifyStatus by mutableStateOf(NotifyGate.status(app))
        private set
    var notifyPrompt by mutableStateOf<NotifyStatus?>(null)
        private set

    var onNeedsNotify: (() -> Unit)? = null
    var onRequestNotificationPermission: (() -> Unit)? = null
    var onOpenExactAlarmSettings: (() -> Unit)? = null
    var onOpenBackgroundSettings: (() -> Unit)? = null

    val backLabel: String
        get() = when (returnScreen) {
            Screen.Upcoming -> "稍后"
            Screen.History -> "历史"
            else -> "今天"
        }

    fun checkNotifyOnAction(context: Context) {
        val status = NotifyGate.status(context)
        notifyStatus = status
        if (NotifyGate.shouldAutoPrompt(context)) {
            notifyPrompt = status
        }
    }

    fun openNotifyPrompt(context: Context) {
        val status = NotifyGate.status(context)
        notifyStatus = status
        if (status.needsAttention) {
            notifyPrompt = status
        }
    }

    fun refreshNotifyStatus(context: Context) {
        val status = NotifyGate.status(context)
        notifyStatus = status
        if (notifyPrompt != null) {
            notifyPrompt = if (status.needsAttention) status else null
        }
    }

    fun dismissNotifyPrompt(context: Context, rememberChoice: Boolean) {
        if (rememberChoice) NotifyGate.dismissPrompt(context)
        notifyPrompt = null
    }

    fun clearNotice() {
        notice = null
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
        store.toggle(id) { done, _ ->
            pinnedCompletedId = if (done) id else pinnedCompletedId.takeUnless { it == id }
        }
    }

    fun toggleUpcoming(id: Long, title: String, scheduleOn: LocalDate) {
        commitUndo()
        store.toggle(id, scheduleOn) { done, key ->
            if (done && key != null) {
                undo = UndoState.Complete("已完成「$title」", id, key)
            }
        }
    }

    fun openToday() {
        screen = Screen.Today
    }

    fun openQuickInput() {
        screen = Screen.Today
        query = ""
        focusInputTick++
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
        commitUndo()
        val bundle = today.value
        store.deleteAll(bundle.open.map { it.id } + bundle.completed.map { it.id })
        pinnedCompletedId = null
    }

    fun clearUpcoming() {
        commitUndo()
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

    fun openDetailFromNotification(id: Long) {
        returnScreen = Screen.Today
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

    fun addImages(id: Long, uris: List<Uri>) = store.addImages(id, uris)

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
        commitUndo()
        val prevDue = item.dueDate
        val prevMinutes = item.minutes
        val (due, minutes) = moveTarget(LocalDate.now(), move)
        if (minutes == null) {
            store.updateDueDate(id, due)
        } else {
            store.updateOnce(id, due, minutes)
            onNeedsNotify?.invoke()
        }
        undo = UndoState.Move("已移到${move.label}", id, prevDue, prevMinutes)
    }

    fun delete(id: Long) {
        commitUndo()
        val fromDetail = screen is Screen.Detail
        store.delete(id)
        if (pinnedCompletedId == id) pinnedCompletedId = null
        if (fromDetail) screen = returnScreen
    }

    fun deleteWithUndo(id: Long, title: String) {
        commitUndo()
        if (pinnedCompletedId == id) pinnedCompletedId = null
        store.deleteForUndo(id) { snapshot ->
            if (snapshot != null) {
                undo = UndoState.Delete("已删除「$title」", snapshot)
            }
        }
    }

    fun performUndo() {
        val current = undo ?: return
        undo = null
        when (current) {
            is UndoState.Delete -> store.restore(current.snapshot)
            is UndoState.Move -> store.restoreOnceSchedule(current.id, current.prevDueDate, current.prevMinutes)
            is UndoState.Complete -> store.uncomplete(current.id, current.occurrence)
        }
    }

    fun commitUndo() {
        val current = undo ?: return
        undo = null
        if (current is UndoState.Delete) {
            store.purgeDeletedFiles(current.snapshot)
        }
    }

    override fun onCleared() {
        commitUndo()
        super.onCleared()
    }

    sealed interface UndoState {
        val label: String

        data class Delete(override val label: String, val snapshot: DeletedTodo) : UndoState
        data class Move(
            override val label: String,
            val id: Long,
            val prevDueDate: LocalDate?,
            val prevMinutes: Int?,
        ) : UndoState
        data class Complete(override val label: String, val id: Long, val occurrence: String) : UndoState
    }

    sealed interface Screen {
        data object Today : Screen
        data object Upcoming : Screen
        data object History : Screen
        data object Cycle : Screen
        data class Detail(val id: Long) : Screen
    }

    private companion object {
        const val KEY_SCREEN = "screen"
        const val KEY_RETURN = "return_screen"
        const val KEY_DRAFT = "draft"
        const val KEY_QUERY = "query"
        const val KEY_CHIP = "chip"
        const val KEY_CATEGORY = "selected_category"

        fun encodeScreen(screen: Screen): String = when (screen) {
            Screen.Today -> "today"
            Screen.Upcoming -> "upcoming"
            Screen.History -> "history"
            Screen.Cycle -> "cycle"
            is Screen.Detail -> "detail:${screen.id}"
        }

        fun decodeScreen(raw: String?): Screen = when {
            raw == "upcoming" -> Screen.Upcoming
            raw == "history" -> Screen.History
            raw == "cycle" -> Screen.Cycle
            raw != null && raw.startsWith("detail:") ->
                raw.removePrefix("detail:").toLongOrNull()?.let { Screen.Detail(it) } ?: Screen.Today
            else -> Screen.Today
        }
    }
}
