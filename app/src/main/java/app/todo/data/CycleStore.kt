package app.todo.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.Handler
import android.os.Looper
import app.todo.model.CycleSettings
import app.todo.model.PeriodSpan
import java.time.LocalDate
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class CycleStore(context: Context) {
    private val db = TodoDatabase(context.applicationContext)
    private val prefs = context.applicationContext.getSharedPreferences("cycle", Context.MODE_PRIVATE)
    private val lock = Any()
    private val ioExecutor = Executors.newSingleThreadExecutor {
        Thread(it, "cycle-store").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = linkedSetOf<() -> Unit>()
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()
    private val _periods = MutableStateFlow<List<PeriodSpan>>(emptyList())
    val periods: StateFlow<List<PeriodSpan>> = _periods.asStateFlow()

    init {
        ioExecutor.execute { ensureLoadedLocked() }
    }

    fun periodsSnapshot(): List<PeriodSpan> = ensureLoadedLocked()

    private fun ensureLoadedLocked(): List<PeriodSpan> = synchronized(lock) {
        if (!_loaded.value) {
            _periods.value = load()
            _loaded.value = true
        }
        _periods.value
    }

    fun addListener(listener: () -> Unit) {
        synchronized(listeners) { listeners.add(listener) }
    }

    fun settings(): CycleSettings = CycleSettings(
        cycleLength = prefs.getInt(KEY_CYCLE, 28).coerceIn(15, 90),
        periodLength = prefs.getInt(KEY_PERIOD, 5).coerceIn(1, 15),
        remindDaysBefore = prefs.getInt(KEY_REMIND_DAYS, 1).coerceIn(0, 7),
        remindMinutes = prefs.getInt(KEY_REMIND_MINUTES, 9 * 60).coerceIn(0, 23 * 60 + 59),
        ovulationRemind = prefs.getBoolean(KEY_OVULATION, false),
    )

    fun setSettings(settings: CycleSettings) {
        prefs.edit()
            .putInt(KEY_CYCLE, settings.cycleLength.coerceIn(15, 90))
            .putInt(KEY_PERIOD, settings.periodLength.coerceIn(1, 15))
            .putInt(KEY_REMIND_DAYS, settings.remindDaysBefore.coerceIn(0, 7))
            .putInt(KEY_REMIND_MINUTES, settings.remindMinutes.coerceIn(0, 23 * 60 + 59))
            .putBoolean(KEY_OVULATION, settings.ovulationRemind)
            .apply()
        notifyListeners()
    }

    fun replace(spans: List<PeriodSpan>) {
        val sorted = spans.sortedBy { it.start }
        _periods.value = sorted
        ioExecutor.execute {
            synchronized(lock) {
                _loaded.value = true
                val database = db.writableDatabase
                database.beginTransaction()
                try {
                    database.delete("periods", null, null)
                    sorted.forEach { span ->
                        val values = ContentValues().apply {
                            put("start_date", span.start.toString())
                            if (span.end == null) putNull("end_date") else put("end_date", span.end.toString())
                        }
                        database.insert("periods", null, values)
                    }
                    database.setTransactionSuccessful()
                } finally {
                    database.endTransaction()
                }
            }
            notifyListeners()
        }
    }

    private fun load(): List<PeriodSpan> {
        val spans = ArrayList<PeriodSpan>()
        db.readableDatabase.query(
            "periods",
            arrayOf("start_date", "end_date"),
            null,
            null,
            null,
            null,
            "start_date",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val start = LocalDate.parse(cursor.getString(0))
                val end = if (cursor.isNull(1)) null else LocalDate.parse(cursor.getString(1))
                spans += PeriodSpan(start, end)
            }
        }
        return spans
    }

    private fun notifyListeners() {
        val snapshot = synchronized(listeners) { listeners.toList() }
        mainHandler.post { snapshot.forEach { it() } }
    }

    private companion object {
        const val KEY_CYCLE = "cycle_length"
        const val KEY_PERIOD = "period_length"
        const val KEY_REMIND_DAYS = "remind_days"
        const val KEY_REMIND_MINUTES = "remind_minutes"
        const val KEY_OVULATION = "ovulation_remind"
    }
}

internal class TodoDatabase(context: Context) : android.database.sqlite.SQLiteOpenHelper(context, "todo.db", null, 6) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE todos (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                notes TEXT NOT NULL,
                repeat TEXT NOT NULL,
                due_date TEXT,
                month INTEGER,
                day INTEGER,
                created_at INTEGER NOT NULL,
                minutes INTEGER,
                category TEXT,
                weekdays INTEGER,
                app_package TEXT,
                widget_lead INTEGER
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE completions (
                todo_id INTEGER NOT NULL,
                occurrence TEXT NOT NULL,
                completed_at INTEGER NOT NULL,
                PRIMARY KEY (todo_id, occurrence)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE images (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                todo_id INTEGER NOT NULL,
                path TEXT NOT NULL,
                position INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS periods (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                start_date TEXT NOT NULL,
                end_date TEXT
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE todos ADD COLUMN minutes INTEGER")
            db.execSQL("ALTER TABLE todos ADD COLUMN category TEXT")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE todos ADD COLUMN weekdays INTEGER")
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE todos ADD COLUMN app_package TEXT")
        }
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE todos ADD COLUMN widget_lead INTEGER")
        }
        if (oldVersion < 6) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS periods (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    start_date TEXT NOT NULL,
                    end_date TEXT
                )
                """.trimIndent(),
            )
        }
    }
}
