package app.todo.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Handler
import android.os.Looper
import app.todo.model.Category
import app.todo.model.Draft
import app.todo.model.Repeat
import app.todo.model.clampedDate
import app.todo.model.clockLabel
import app.todo.model.fullDate
import app.todo.model.occurrenceKey
import app.todo.model.occursOnToday
import app.todo.model.shortDate
import app.todo.model.showsInWidget
import app.todo.model.upcomingDate
import app.todo.model.nextUncompletedReminder
import app.todo.model.nextWeekday
import app.todo.model.remindsOn
import app.todo.model.weekKey
import app.todo.model.weekdaysLabel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.Executors

data class TodoItem(
    val id: Long,
    val title: String,
    val notes: String,
    val repeat: Repeat,
    val dueDate: LocalDate?,
    val month: Int?,
    val day: Int?,
    val subtitle: String?,
    val imagePaths: List<String>,
    val minutes: Int?,
    val category: Category?,
    val timeLabel: String?,
    val weekdays: Int? = null,
    val appPackage: String? = null,
    val widgetLeadMinutes: Int? = null,
    val scheduleOn: LocalDate? = null,
)

private fun TodoItem.asDraft() = Draft(
    title, repeat, dueDate, month, day, minutes, category, weekdays, widgetLeadMinutes,
)

data class TodayBundle(
    val date: LocalDate,
    val open: List<TodoItem>,
    val completed: List<TodoItem>,
    val widgetOpen: List<TodoItem> = emptyList(),
)

data class UpcomingBundle(
    val date: LocalDate,
    val items: List<TodoItem>,
)

data class HistoryEntry(
    val item: TodoItem,
    val occurrence: String,
    val completedOn: LocalDate,
)

data class HistoryBundle(
    val date: LocalDate,
    val entries: List<HistoryEntry>,
)

data class ReminderPlan(
    val id: Long,
    val atMillis: Long,
    val title: String,
)

data class StoreChange(
    val widget: Boolean = true,
    val alarms: Boolean = true,
    val dismissedIds: Set<Long> = emptySet(),
)

data class DeletedCompletion(
    val occurrence: String,
    val completedAt: Long,
)

data class DeletedImage(
    val position: Int,
    val path: String,
)

class DeletedTodo(
    val id: Long,
    val title: String,
    val notes: String,
    val repeat: Repeat,
    val dueDate: LocalDate?,
    val month: Int?,
    val day: Int?,
    val createdAt: Long,
    val minutes: Int?,
    val category: Category?,
    val weekdays: Int?,
    val appPackage: String?,
    val widgetLeadMinutes: Int?,
    val completions: List<DeletedCompletion>,
    val images: List<DeletedImage>,
)

class TodoStore(context: Context) {
    private val appContext = context.applicationContext
    private val db = TodoDatabase(appContext)
    private val lock = Any()
    private val ioExecutor = Executors.newSingleThreadExecutor {
        Thread(it, "todo-store").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = linkedSetOf<(StoreChange) -> Unit>()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _today = MutableStateFlow(TodayBundle(LocalDate.now(), emptyList(), emptyList()))
    private val _upcoming = MutableStateFlow(UpcomingBundle(LocalDate.now(), emptyList()))
    private val _history = MutableStateFlow(HistoryBundle(LocalDate.now(), emptyList()))
    val today: StateFlow<TodayBundle> = _today.asStateFlow()
    val upcoming: StateFlow<UpcomingBundle> = _upcoming.asStateFlow()
    val history: StateFlow<HistoryBundle> = _history.asStateFlow()

    init {
        ioExecutor.execute {
            synchronized(lock) { ensureLoadedLocked() }
        }
    }

    private fun zone(): ZoneId = ZoneId.systemDefault()

    private fun ensureLoadedLocked() {
        if (!_loaded.value) {
            reloadLocked()
        }
    }

    fun addListener(listener: (StoreChange) -> Unit) {
        synchronized(listeners) { listeners.add(listener) }
    }

    fun peekToday(): TodayBundle = synchronized(lock) {
        ensureLoadedLocked()
        val now = LocalDateTime.now()
        val current = _today.value
        val nowMinutes = now.hour * 60 + now.minute
        if (current.date != now.toLocalDate() || widgetWindowChanged(current, now.toLocalDate(), nowMinutes)) {
            reloadLocked()
        }
        _today.value
    }

    fun refresh() {
        ioExecutor.execute {
            synchronized(lock) { reloadLocked() }
            notifyListeners(StoreChange())
        }
    }

    fun refreshBlocking() {
        synchronized(lock) { reloadLocked() }
        notifyListeners(StoreChange())
    }

    fun refreshIfTickChanged() {
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val nowMinutes = now.hour * 60 + now.minute
        val current = _today.value
        val dateChanged = current.date != today
        val widgetChanged = widgetWindowChanged(current, today, nowMinutes)
        if (!dateChanged && !widgetChanged) return
        ioExecutor.execute {
            synchronized(lock) { reloadLocked() }
            notifyListeners(StoreChange(widget = true, alarms = dateChanged))
        }
    }

    private fun widgetWindowChanged(bundle: TodayBundle, today: LocalDate, nowMinutes: Int): Boolean {
        val shownIds = bundle.widgetOpen.mapTo(HashSet()) { it.id }
        return bundle.open.any { item ->
            showsInWidget(item.asDraft(), today, nowMinutes) != (item.id in shownIds)
        }
    }

    fun insert(draft: Draft) {
        ioExecutor.execute {
            synchronized(lock) {
                val values = ContentValues().apply {
                    put("title", draft.title)
                    put("notes", "")
                    put("repeat", draft.repeat.name)
                    if (draft.dueDate == null) putNull("due_date") else put("due_date", draft.dueDate.toString())
                    if (draft.month == null) putNull("month") else put("month", draft.month)
                    if (draft.day == null) putNull("day") else put("day", draft.day)
                    if (draft.minutes == null) putNull("minutes") else put("minutes", draft.minutes)
                    if (draft.category == null) putNull("category") else put("category", draft.category.name)
                    if (draft.weekdays == null) putNull("weekdays") else put("weekdays", draft.weekdays)
                    if (draft.widgetLeadMinutes == null) putNull("widget_lead") else put("widget_lead", draft.widgetLeadMinutes)
                    put("created_at", System.currentTimeMillis())
                }
                db.writableDatabase.insert("todos", null, values)
                reloadLocked()
            }
            notifyListeners(StoreChange(widget = true, alarms = draft.minutes != null))
        }
    }

    fun toggle(
        id: Long,
        onDate: LocalDate = LocalDate.now(),
        onResult: ((Boolean, String?) -> Unit)? = null,
    ) {
        ioExecutor.execute {
            val (done, key) = toggleBlocking(id, onDate)
            if (onResult != null) {
                mainHandler.post { onResult(done, key) }
            }
        }
    }

    fun toggleBlocking(id: Long, onDate: LocalDate = LocalDate.now()): Pair<Boolean, String?> {
        val (result, dismissed) = synchronized(lock) {
            ensureLoadedLocked()
            val raw = findLocked(id) ?: return false to null
            val key = occurrenceKey(raw.repeat, onDate, raw.weekdays)
            val todayKey = occurrenceKey(raw.repeat, LocalDate.now(), raw.weekdays)
            val done = hasCompletionLocked(id, key)
            if (done) {
                db.writableDatabase.delete(
                    "completions",
                    "todo_id = ? AND occurrence = ?",
                    arrayOf(id.toString(), key),
                )
            } else {
                val values = ContentValues().apply {
                    put("todo_id", id)
                    put("occurrence", key)
                    put("completed_at", System.currentTimeMillis())
                }
                db.writableDatabase.insertWithOnConflict(
                    "completions",
                    null,
                    values,
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
            }
            reloadLocked()
            val cleared = if (!done && key == todayKey) setOf(id) else emptySet()
            (!done to key) to cleared
        }
        notifyListeners(StoreChange(dismissedIds = dismissed))
        return result
    }

    fun completeToday(id: Long) {
        ioExecutor.execute {
            completeTodayBlocking(id)
        }
    }

    fun completeTodayBlocking(id: Long): Boolean {
        val changed = synchronized(lock) {
            ensureLoadedLocked()
            val raw = findLocked(id) ?: return@synchronized false
            val key = occurrenceKey(raw.repeat, LocalDate.now(), raw.weekdays)
            if (hasCompletionLocked(id, key)) return@synchronized false
            val values = ContentValues().apply {
                put("todo_id", id)
                put("occurrence", key)
                put("completed_at", System.currentTimeMillis())
            }
            db.writableDatabase.insertWithOnConflict(
                "completions",
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE,
            )
            reloadLocked()
            true
        }
        if (changed) notifyListeners(StoreChange(dismissedIds = setOf(id)))
        return changed
    }

    fun updateTitle(id: Long, title: String) {
        val cleaned = title.replace('\n', ' ').trim()
        if (cleaned.isEmpty()) return
        update(id, StoreChange(widget = true, alarms = true)) { put("title", cleaned) }
    }

    fun updateNotes(id: Long, notes: String) {
        update(id, StoreChange(widget = false, alarms = false)) { put("notes", notes) }
    }

    fun updateRepeat(id: Long, repeat: Repeat) {
        ioExecutor.execute {
            synchronized(lock) {
                val raw = findLocked(id) ?: return@execute
                val today = LocalDate.now()
                val values = ContentValues()
                when (repeat) {
                    Repeat.DAILY -> {
                        values.put("repeat", Repeat.DAILY.name)
                        values.putNull("due_date")
                        values.putNull("month")
                        values.putNull("day")
                        values.putNull("weekdays")
                    }
                    Repeat.WEEKLY -> {
                        values.put("repeat", Repeat.WEEKLY.name)
                        values.putNull("due_date")
                        values.putNull("month")
                        values.putNull("day")
                        val mask = raw.weekdays?.takeIf { it != 0 }
                        if (mask == null) values.putNull("weekdays") else values.put("weekdays", mask)
                    }
                    Repeat.YEARLY -> {
                        val month = raw.month ?: raw.dueDate?.monthValue ?: today.monthValue
                        val day = raw.day ?: raw.dueDate?.dayOfMonth ?: today.dayOfMonth
                        values.put("repeat", Repeat.YEARLY.name)
                        values.putNull("due_date")
                        values.put("month", month)
                        values.put("day", day)
                        values.putNull("weekdays")
                    }
                    Repeat.ONCE -> {
                        val due = raw.dueDate ?: raw.month?.let { month ->
                            raw.day?.let { day -> clampedDate(today.year, month, day).let { date ->
                                if (date.isBefore(today)) clampedDate(today.year + 1, month, day) else date
                            } }
                        }
                        values.put("repeat", Repeat.ONCE.name)
                        if (due == null) values.putNull("due_date") else values.put("due_date", due.toString())
                        values.putNull("month")
                        values.putNull("day")
                        values.putNull("weekdays")
                    }
                }
                db.writableDatabase.update("todos", values, "id = ?", arrayOf(id.toString()))
                reloadLocked()
            }
            notifyListeners(StoreChange())
        }
    }

    fun updateDueDate(id: Long, dueDate: LocalDate?) {
        update(id, StoreChange()) {
            if (dueDate == null) putNull("due_date") else put("due_date", dueDate.toString())
        }
    }

    fun updateOnce(id: Long, dueDate: LocalDate, minutes: Int) {
        update(id, StoreChange()) {
            put("due_date", dueDate.toString())
            put("minutes", minutes)
        }
    }

    fun restoreOnceSchedule(id: Long, dueDate: LocalDate?, minutes: Int?) {
        update(id, StoreChange()) {
            if (dueDate == null) putNull("due_date") else put("due_date", dueDate.toString())
            if (minutes == null) {
                putNull("minutes")
                putNull("widget_lead")
            } else {
                put("minutes", minutes)
            }
        }
    }

    fun reminderPlans(now: LocalDateTime = LocalDateTime.now()): List<ReminderPlan> = synchronized(lock) {
        ensureLoadedLocked()
        val today = now.toLocalDate()
        val nowMinutes = now.hour * 60 + now.minute
        val completions = loadCompletionsLocked()
        val currentZone = zone()
        loadRawsLocked().mapNotNull { raw ->
            val occurrences = completions[raw.id].orEmpty().mapTo(HashSet()) { it.occurrence }
            val whenAt = nextUncompletedReminder(raw.draft(), today, nowMinutes, occurrences)
                ?: return@mapNotNull null
            ReminderPlan(raw.id, whenAt.atZone(currentZone).toInstant().toEpochMilli(), raw.title)
        }
    }

    fun claimReminder(id: Long, firedAt: Long): String? = synchronized(lock) {
        ensureLoadedLocked()
        if (kotlin.math.abs(System.currentTimeMillis() - firedAt) > 120 * 60_000L) return null
        val raw = findLocked(id) ?: return null
        val minutes = raw.minutes ?: return null
        val fired = Instant.ofEpochMilli(firedAt).atZone(zone()).toLocalDateTime()
        val firedMinutes = fired.hour * 60 + fired.minute
        val delta = kotlin.math.abs(firedMinutes - minutes)
        if (delta > 90 && 24 * 60 - delta > 90) return null
        if (!remindsOn(raw.draft(), fired.toLocalDate())) return null
        val key = occurrenceKey(raw.repeat, fired.toLocalDate(), raw.weekdays)
        if (hasCompletionLocked(id, key)) return null
        raw.title
    }

    fun claimSnoozeReminder(id: Long): String? = synchronized(lock) {
        ensureLoadedLocked()
        val raw = findLocked(id) ?: return null
        val key = occurrenceKey(raw.repeat, LocalDate.now(), raw.weekdays)
        if (hasCompletionLocked(id, key)) return null
        raw.title
    }

    fun updateMonthDay(id: Long, month: Int, day: Int) {
        update(id, StoreChange()) {
            put("month", month)
            put("day", day)
        }
    }

    fun updateMinutes(id: Long, minutes: Int?) {
        val change = StoreChange(dismissedIds = if (minutes == null) setOf(id) else emptySet())
        update(id, change) {
            if (minutes == null) {
                putNull("minutes")
                putNull("widget_lead")
            } else {
                put("minutes", minutes)
            }
        }
    }

    fun updateCategory(id: Long, category: Category?) {
        update(id, StoreChange(widget = true, alarms = false)) {
            if (category == null) putNull("category") else put("category", category.name)
        }
    }

    fun updateWeekdays(id: Long, weekdays: Int) {
        update(id, StoreChange()) {
            if (weekdays == 0) putNull("weekdays") else put("weekdays", weekdays)
        }
    }

    fun updateWidgetLead(id: Long, leadMinutes: Int?) {
        update(id, StoreChange(widget = true, alarms = false)) {
            if (leadMinutes == null || leadMinutes == 60) putNull("widget_lead") else put("widget_lead", leadMinutes)
        }
    }

    fun updateApp(id: Long, packageName: String?) {
        update(id, StoreChange(widget = true, alarms = false)) {
            if (packageName.isNullOrBlank()) putNull("app_package") else put("app_package", packageName)
        }
    }

    fun addImages(id: Long, uris: List<Uri>) {
        if (uris.isEmpty()) return
        ioExecutor.execute {
            synchronized(lock) {
                val existing = imagePathsLocked(id).size
                val database = db.writableDatabase
                database.beginTransaction()
                try {
                    var position = existing
                    for (uri in uris) {
                        if (position >= 9) break
                        val path = copyImage(uri) ?: continue
                        val values = ContentValues().apply {
                            put("todo_id", id)
                            put("path", path)
                            put("position", position)
                        }
                        database.insert("images", null, values)
                        position += 1
                    }
                    database.setTransactionSuccessful()
                } finally {
                    database.endTransaction()
                }
                reloadLocked()
            }
            notifyListeners(StoreChange(widget = false, alarms = false))
        }
    }

    fun removeImage(id: Long, path: String) {
        ioExecutor.execute {
            synchronized(lock) {
                db.writableDatabase.delete(
                    "images",
                    "todo_id = ? AND path = ?",
                    arrayOf(id.toString(), path),
                )
                File(path).delete()
                reloadLocked()
            }
            notifyListeners(StoreChange(widget = false, alarms = false))
        }
    }

    fun delete(id: Long) = deleteAll(listOf(id))

    fun deleteForUndo(id: Long, onDeleted: (DeletedTodo?) -> Unit) {
        ioExecutor.execute {
            val snapshot = synchronized(lock) {
                val raw = findLocked(id) ?: return@synchronized null
                val completions = loadCompletionsLocked()[id].orEmpty()
                    .map { DeletedCompletion(it.occurrence, it.completedAt) }
                val images = loadImageEntriesLocked(id)
                val database = db.writableDatabase
                database.beginTransaction()
                try {
                    val args = arrayOf(id.toString())
                    database.delete("images", "todo_id = ?", args)
                    database.delete("completions", "todo_id = ?", args)
                    database.delete("todos", "id = ?", args)
                    database.setTransactionSuccessful()
                } finally {
                    database.endTransaction()
                }
                reloadLocked()
                DeletedTodo(
                    id = raw.id,
                    title = raw.title,
                    notes = raw.notes,
                    repeat = raw.repeat,
                    dueDate = raw.dueDate,
                    month = raw.month,
                    day = raw.day,
                    createdAt = raw.createdAt,
                    minutes = raw.minutes,
                    category = raw.category,
                    weekdays = raw.weekdays,
                    appPackage = raw.appPackage,
                    widgetLeadMinutes = raw.widgetLeadMinutes,
                    completions = completions,
                    images = images,
                )
            }
            if (snapshot != null) notifyListeners(StoreChange(dismissedIds = setOf(id)))
            mainHandler.post { onDeleted(snapshot) }
        }
    }

    fun restore(snapshot: DeletedTodo) {
        ioExecutor.execute {
            synchronized(lock) {
                val database = db.writableDatabase
                database.beginTransaction()
                try {
                    val values = ContentValues().apply {
                        put("id", snapshot.id)
                        put("title", snapshot.title)
                        put("notes", snapshot.notes)
                        put("repeat", snapshot.repeat.name)
                        if (snapshot.dueDate == null) putNull("due_date") else put("due_date", snapshot.dueDate.toString())
                        if (snapshot.month == null) putNull("month") else put("month", snapshot.month)
                        if (snapshot.day == null) putNull("day") else put("day", snapshot.day)
                        if (snapshot.minutes == null) putNull("minutes") else put("minutes", snapshot.minutes)
                        if (snapshot.category == null) putNull("category") else put("category", snapshot.category.name)
                        if (snapshot.weekdays == null) putNull("weekdays") else put("weekdays", snapshot.weekdays)
                        if (snapshot.appPackage == null) putNull("app_package") else put("app_package", snapshot.appPackage)
                        if (snapshot.widgetLeadMinutes == null) putNull("widget_lead") else put("widget_lead", snapshot.widgetLeadMinutes)
                        put("created_at", snapshot.createdAt)
                    }
                    database.insertWithOnConflict("todos", null, values, SQLiteDatabase.CONFLICT_REPLACE)
                    for (completion in snapshot.completions) {
                        val cValues = ContentValues().apply {
                            put("todo_id", snapshot.id)
                            put("occurrence", completion.occurrence)
                            put("completed_at", completion.completedAt)
                        }
                        database.insertWithOnConflict("completions", null, cValues, SQLiteDatabase.CONFLICT_REPLACE)
                    }
                    for (image in snapshot.images) {
                        val iValues = ContentValues().apply {
                            put("todo_id", snapshot.id)
                            put("path", image.path)
                            put("position", image.position)
                        }
                        database.insert("images", null, iValues)
                    }
                    database.setTransactionSuccessful()
                } finally {
                    database.endTransaction()
                }
                reloadLocked()
            }
            notifyListeners(StoreChange())
        }
    }

    fun purgeDeletedFiles(snapshot: DeletedTodo) {
        if (snapshot.images.isEmpty()) return
        ioExecutor.execute {
            snapshot.images.forEach { File(it.path).delete() }
        }
    }

    fun deleteAll(ids: Collection<Long>) {
        val unique = ids.distinct()
        if (unique.isEmpty()) return
        ioExecutor.execute {
            synchronized(lock) {
                val paths = unique.flatMap { imagePathsLocked(it) }
                val database = db.writableDatabase
                database.beginTransaction()
                try {
                    for (id in unique) {
                        val args = arrayOf(id.toString())
                        database.delete("images", "todo_id = ?", args)
                        database.delete("completions", "todo_id = ?", args)
                        database.delete("todos", "id = ?", args)
                    }
                    database.setTransactionSuccessful()
                } finally {
                    database.endTransaction()
                }
                paths.forEach { File(it).delete() }
                reloadLocked()
            }
            notifyListeners(StoreChange(dismissedIds = unique.toSet()))
        }
    }

    fun uncomplete(id: Long, occurrence: String) {
        ioExecutor.execute {
            synchronized(lock) {
                db.writableDatabase.delete(
                    "completions",
                    "todo_id = ? AND occurrence = ?",
                    arrayOf(id.toString(), occurrence),
                )
                reloadLocked()
            }
            notifyListeners(StoreChange())
        }
    }

    private fun update(id: Long, change: StoreChange, fill: ContentValues.() -> Unit) {
        ioExecutor.execute {
            synchronized(lock) {
                val values = ContentValues().apply(fill)
                db.writableDatabase.update("todos", values, "id = ?", arrayOf(id.toString()))
                reloadLocked()
            }
            notifyListeners(change)
        }
    }

    private fun reloadLocked() {
        val today = LocalDate.now()
        val now = LocalTime.now()
        val nowMinutes = now.hour * 60 + now.minute
        val raws = loadRawsLocked()
        val completions = loadCompletionsLocked()
        val images = loadImagesLocked()
        val open = ArrayList<TodoItem>()
        val completed = ArrayList<Pair<Long, TodoItem>>()
        val upcoming = ArrayList<Pair<LocalDate, TodoItem>>()
        val history = ArrayList<Pair<Long, HistoryEntry>>()

        for (raw in raws) {
            val records = completions[raw.id].orEmpty()
            val doneToday = records.any { it.occurrence == occurrenceKey(raw.repeat, today, raw.weekdays) }
            val completedAt = records
                .filter { millisToDate(it.completedAt) == today }
                .maxOfOrNull { it.completedAt }
            val draft = raw.draft()
            val paths = images[raw.id].orEmpty()
            for (record in records) {
                history += record.completedAt to HistoryEntry(
                    item = raw.toItem(today, paths, place = Place.HISTORY),
                    occurrence = record.occurrence,
                    completedOn = millisToDate(record.completedAt),
                )
            }
            if (!doneToday && occursOnToday(draft, today)) {
                open += raw.toItem(today, paths, place = Place.TODAY)
            } else if (doneToday && completedAt != null) {
                completed += completedAt to raw.toItem(today, paths, place = Place.TODAY)
            }
            val completedThisYear = records.any { it.occurrence == today.year.toString() }
            val next = upcomingDate(draft, today, completedThisYear, completedToday = doneToday)
                ?.let { advancePastCompleted(raw, it, records) }
            if (next != null) {
                upcoming += next to raw.toItem(today, paths, place = Place.UPCOMING, upcomingOn = next)
            }
        }

        _today.value = TodayBundle(
            date = today,
            open = open,
            completed = completed.sortedBy { it.first }.map { it.second },
            widgetOpen = open.filter { item ->
                showsInWidget(item.asDraft(), today, nowMinutes)
            },
        )
        _upcoming.value = UpcomingBundle(
            date = today,
            items = upcoming.sortedWith(compareBy({ it.first }, { it.second.id })).map { it.second },
        )
        _history.value = HistoryBundle(
            date = today,
            entries = history.sortedByDescending { it.first }.map { it.second },
        )
        _loaded.value = true
    }

    private fun advancePastCompleted(
        raw: RawTodo,
        initial: LocalDate,
        records: List<CompletionRecord>,
    ): LocalDate? {
        if (records.isEmpty()) return initial
        var candidate: LocalDate? = initial
        when (raw.repeat) {
            Repeat.ONCE -> {
                if (records.any { it.occurrence == "once" }) return null
            }
            Repeat.DAILY -> {
                var steps = 0
                while (candidate != null && steps < 366 && records.any { it.occurrence == candidate.toString() }) {
                    candidate = candidate.plusDays(1)
                    steps++
                }
            }
            Repeat.WEEKLY -> {
                val mask = raw.weekdays?.takeIf { it != 0 }
                var steps = 0
                if (mask != null) {
                    while (candidate != null && steps < 52 && records.any { it.occurrence == candidate.toString() }) {
                        candidate = nextWeekday(candidate, mask, includeToday = false)
                        steps++
                    }
                } else {
                    while (candidate != null && steps < 52 && records.any { it.occurrence == weekKey(candidate) }) {
                        candidate = candidate.plusWeeks(1)
                        steps++
                    }
                }
            }
            Repeat.YEARLY -> {
                val month = raw.month ?: return initial
                val day = raw.day ?: return initial
                var steps = 0
                while (candidate != null && steps < 10 && records.any { it.occurrence == candidate.year.toString() }) {
                    candidate = clampedDate(candidate.year + 1, month, day)
                    steps++
                }
            }
        }
        return candidate
    }

    private fun findLocked(id: Long): RawTodo? = loadRawsLocked().firstOrNull { it.id == id }

    private fun hasCompletionLocked(id: Long, occurrence: String): Boolean {
        db.readableDatabase.query(
            "completions",
            arrayOf("todo_id"),
            "todo_id = ? AND occurrence = ?",
            arrayOf(id.toString(), occurrence),
            null,
            null,
            null,
        ).use { return it.moveToFirst() }
    }

    private fun loadRawsLocked(): List<RawTodo> {
        val items = ArrayList<RawTodo>()
        db.readableDatabase.query(
            "todos",
            arrayOf(
                "id", "title", "notes", "repeat", "due_date", "month", "day",
                "created_at", "minutes", "category", "weekdays", "app_package", "widget_lead",
            ),
            null,
            null,
            null,
            null,
            "created_at DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                items += RawTodo(
                    id = cursor.getLong(0),
                    title = cursor.getString(1),
                    notes = cursor.getString(2),
                    repeat = Repeat.valueOf(cursor.getString(3)),
                    dueDate = cursor.getString(4)?.let(LocalDate::parse),
                    month = cursor.takeInt(5),
                    day = cursor.takeInt(6),
                    createdAt = cursor.getLong(7),
                    minutes = cursor.takeInt(8),
                    category = cursor.getString(9)?.let { name ->
                        Category.entries.firstOrNull { it.name == name }
                    },
                    weekdays = cursor.takeInt(10),
                    appPackage = cursor.getString(11),
                    widgetLeadMinutes = cursor.takeInt(12),
                )
            }
        }
        return items
    }

    private fun loadCompletionsLocked(): Map<Long, List<CompletionRecord>> {
        val map = HashMap<Long, MutableList<CompletionRecord>>()
        db.readableDatabase.query(
            "completions",
            arrayOf("todo_id", "occurrence", "completed_at"),
            null,
            null,
            null,
            null,
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                map.getOrPut(id) { ArrayList() } += CompletionRecord(cursor.getString(1), cursor.getLong(2))
            }
        }
        return map
    }

    private fun loadImagesLocked(): Map<Long, List<String>> {
        val map = HashMap<Long, MutableList<Pair<Int, String>>>()
        db.readableDatabase.query(
            "images",
            arrayOf("todo_id", "path", "position"),
            null,
            null,
            null,
            null,
            "position ASC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                map.getOrPut(cursor.getLong(0)) { ArrayList() } += cursor.getInt(2) to cursor.getString(1)
            }
        }
        return map.mapValues { (_, pairs) -> pairs.sortedBy { it.first }.map { it.second } }
    }

    private fun imagePathsLocked(id: Long): List<String> = loadImagesLocked()[id].orEmpty()

    private fun loadImageEntriesLocked(id: Long): List<DeletedImage> {
        val list = ArrayList<DeletedImage>()
        db.readableDatabase.query(
            "images",
            arrayOf("position", "path"),
            "todo_id = ?",
            arrayOf(id.toString()),
            null,
            null,
            "position ASC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list += DeletedImage(cursor.getInt(0), cursor.getString(1))
            }
        }
        return list
    }

    private fun copyImage(uri: Uri): String? {
        val directory = File(appContext.filesDir, "images").apply { mkdirs() }
        val mime = appContext.contentResolver.getType(uri)
        val extension = when (mime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            else -> "jpg"
        }
        val destination = File(directory, "${UUID.randomUUID()}.$extension")
        return try {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                destination.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            destination.absolutePath
        } catch (_: Exception) {
            destination.delete()
            null
        }
    }

    private fun millisToDate(millis: Long): LocalDate {
        return Instant.ofEpochMilli(millis).atZone(zone()).toLocalDate()
    }

    private fun notifyListeners(change: StoreChange) {
        val snapshot = synchronized(listeners) { listeners.toList() }
        mainHandler.post {
            snapshot.forEach { it(change) }
        }
    }

    private data class CompletionRecord(val occurrence: String, val completedAt: Long)

    private enum class Place { TODAY, UPCOMING, HISTORY }

    private data class RawTodo(
        val id: Long,
        val title: String,
        val notes: String,
        val repeat: Repeat,
        val dueDate: LocalDate?,
        val month: Int?,
        val day: Int?,
        val createdAt: Long,
        val minutes: Int?,
        val category: Category?,
        val weekdays: Int?,
        val appPackage: String?,
        val widgetLeadMinutes: Int?,
    ) {
        fun draft() = Draft(title, repeat, dueDate, month, day, minutes, category, weekdays, widgetLeadMinutes)

        fun toItem(
            today: LocalDate,
            imagePaths: List<String>,
            place: Place,
            upcomingOn: LocalDate? = null,
        ): TodoItem {
            val base = when (repeat) {
                Repeat.DAILY -> if (place == Place.UPCOMING && upcomingOn != null) {
                    "每天 · ${shortDate(upcomingOn, today)}"
                } else {
                    "每天"
                }
                Repeat.WEEKLY -> {
                    val label = weekdaysLabel(weekdays ?: 0)
                    if (place == Place.UPCOMING && upcomingOn != null) {
                        "$label · ${shortDate(upcomingOn, today)}"
                    } else {
                        label
                    }
                }
                Repeat.YEARLY -> if (place == Place.UPCOMING && upcomingOn != null) {
                    "每年 · ${fullDate(upcomingOn, today)}"
                } else {
                    "每年"
                }
                Repeat.ONCE -> when (place) {
                    Place.TODAY -> dueDate?.takeIf { it != today }?.let { shortDate(it, today) }
                    Place.UPCOMING -> upcomingOn?.let { if (it == today) "今天" else fullDate(it, today) }
                    Place.HISTORY -> null
                }
            }
            val timeLabel = minutes?.let(::clockLabel)
            val subtitle = listOfNotNull(base, category?.label, timeLabel).joinToString(" · ").ifBlank { null }
            return TodoItem(
                id, title, notes, repeat, dueDate, month, day, subtitle, imagePaths, minutes, category, timeLabel,
                weekdays, appPackage, widgetLeadMinutes,
                scheduleOn = if (place == Place.UPCOMING) upcomingOn else null,
            )
        }
    }
}

private fun android.database.Cursor.takeInt(index: Int): Int? {
    return if (isNull(index)) null else getInt(index)
}

