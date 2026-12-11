package app.todo.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields

enum class Repeat {
    ONCE,
    DAILY,
    WEEKLY,
    YEARLY,
}

enum class Category(val label: String) {
    LIFE("生活"),
    GAME("游戏"),
    WORK("牛马"),
    OTHER("其他"),
}

data class Draft(
    val title: String,
    val repeat: Repeat,
    val dueDate: LocalDate?,
    val month: Int?,
    val day: Int?,
    val minutes: Int? = null,
    val category: Category? = null,
    val weekdays: Int? = null,
    val widgetLeadMinutes: Int? = null,
)

fun clockLabel(minutes: Int): String = "%d:%02d".format(minutes / 60, minutes % 60)

fun weekdayBit(day: DayOfWeek): Int = 1 shl (day.value - 1)

fun hasWeekday(mask: Int, day: DayOfWeek): Boolean = mask and weekdayBit(day) != 0

fun weekdayRange(start: DayOfWeek, end: DayOfWeek): Int {
    var mask = 0
    var day = start
    repeat(7) {
        mask = mask or weekdayBit(day)
        if (day == end) return mask
        day = day.plus(1)
    }
    return mask
}

fun weekdaysLabel(mask: Int): String {
    val days = DayOfWeek.entries.filter { hasWeekday(mask, it) }
    if (days.isEmpty()) return "每周"
    if (days.size == 7) return "每周每天"
    if (days == listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)) {
        return "每周工作日"
    }
    if (days == listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)) return "每周末"
    val names = days.joinToString("") { day ->
        when (day) {
            DayOfWeek.MONDAY -> "一"
            DayOfWeek.TUESDAY -> "二"
            DayOfWeek.WEDNESDAY -> "三"
            DayOfWeek.THURSDAY -> "四"
            DayOfWeek.FRIDAY -> "五"
            DayOfWeek.SATURDAY -> "六"
            DayOfWeek.SUNDAY -> "日"
        }
    }
    return "每周$names"
}

fun nextWeekday(today: LocalDate, mask: Int, includeToday: Boolean): LocalDate? {
    if (mask == 0) return null
    var date = if (includeToday) today else today.plusDays(1)
    repeat(7) {
        if (hasWeekday(mask, date.dayOfWeek)) return date
        date = date.plusDays(1)
    }
    return null
}

fun occursOnToday(draft: Draft, today: LocalDate): Boolean = when (draft.repeat) {
    Repeat.DAILY -> true
    Repeat.WEEKLY -> {
        val mask = draft.weekdays?.takeIf { it != 0 }
        mask == null || hasWeekday(mask, today.dayOfWeek)
    }
    Repeat.ONCE -> draft.dueDate == null || !draft.dueDate.isAfter(today)
    Repeat.YEARLY -> {
        val month = draft.month ?: return false
        val day = draft.day ?: return false
        clampedDate(today.year, month, day) == today
    }
}

fun showsInWidget(draft: Draft, today: LocalDate, nowMinutes: Int = 24 * 60): Boolean {
    if (!occursOnToday(draft, today)) return false
    val minutes = draft.minutes ?: return true
    val overdue = draft.repeat == Repeat.ONCE && draft.dueDate != null && draft.dueDate.isBefore(today)
    if (overdue) return true
    val lead = (draft.widgetLeadMinutes ?: 60).coerceAtLeast(0)
    return nowMinutes >= minutes - lead
}

fun upcomingDate(
    draft: Draft,
    today: LocalDate,
    completedThisYear: Boolean,
    completedToday: Boolean = false,
): LocalDate? {
    return when (draft.repeat) {
        Repeat.DAILY -> if (completedToday) today.plusDays(1) else null
        Repeat.WEEKLY -> {
            val mask = draft.weekdays?.takeIf { it != 0 }
            if (mask == null) {
                if (completedToday) nextWeekStart(today) else null
            } else if (!completedToday && hasWeekday(mask, today.dayOfWeek)) {
                null
            } else {
                nextWeekday(today, mask, includeToday = false)
            }
        }
        Repeat.ONCE -> if (completedToday) null else draft.dueDate?.takeIf { it.isAfter(today) }
        Repeat.YEARLY -> {
            val month = draft.month ?: return null
            val day = draft.day ?: return null
            val thisYear = clampedDate(today.year, month, day)
            when {
                !completedThisYear && thisYear.isAfter(today) -> thisYear
                !completedThisYear && thisYear == today -> null
                else -> clampedDate(today.year + 1, month, day)
            }
        }
    }
}

fun weekKey(today: LocalDate): String {
    val fields = WeekFields.ISO
    val year = today.get(fields.weekBasedYear())
    val week = today.get(fields.weekOfWeekBasedYear())
    return "$year-W$week"
}

fun nextWeekStart(today: LocalDate): LocalDate = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))

fun occurrenceKey(repeat: Repeat, today: LocalDate, weekdays: Int? = null): String = when (repeat) {
    Repeat.ONCE -> "once"
    Repeat.DAILY -> today.toString()
    Repeat.WEEKLY -> if (weekdays == null || weekdays == 0) weekKey(today) else today.toString()
    Repeat.YEARLY -> today.year.toString()
}

fun widgetLeadLabel(leadMinutes: Int?): String = when (val minutes = leadMinutes ?: 60) {
    0 -> "到点显示"
    60 -> "提前 1 小时"
    else -> "提前 ${minutes / 60} 小时"
}

fun widgetFit(
    heightDp: Int,
    itemCount: Int,
    maxRows: Int = 8,
    hasTabs: Boolean = true,
): Pair<Int, Int> {
    if (itemCount <= 0) return 0 to 0
    val headerDp = if (hasTabs) 68 else 40
    val capacity = if (heightDp <= 0) {
        3
    } else {
        ((heightDp - headerDp) / 32).coerceIn(1, maxRows)
    }
    if (itemCount <= capacity) return itemCount to 0
    val shown = (capacity - 1).coerceAtLeast(0)
    return shown to (itemCount - shown)
}

data class WidgetFit(val shown: Int, val extra: Int, val showMoreRow: Boolean)

fun widgetFitRows(
    heightDp: Int,
    rowHeightsDp: List<Int>,
    maxRows: Int = 8,
    hasTabs: Boolean = true,
    lastRowSavingsDp: Int = 0,
    extraHeaderDp: Int = 0,
): WidgetFit {
    if (rowHeightsDp.isEmpty()) return WidgetFit(0, 0, false)
    val headerDp = (if (hasTabs) 63 else 38) + extraHeaderDp
    val moreDp = 24
    val available = if (heightDp <= 0) 108 else (heightDp - headerDp).coerceAtLeast(0)
    if (rowHeightsDp.size == 1) return WidgetFit(1, 0, false)
    val limit = minOf(rowHeightsDp.size, maxRows)
    var used = 0
    var shown = 0
    for (i in 0 until limit) {
        val h = rowHeightsDp[i]
        if (shown > 0 && used + h - lastRowSavingsDp > available) break
        used += h
        shown++
    }
    val extra = rowHeightsDp.size - shown
    if (extra <= 0) return WidgetFit(shown, 0, false)
    val usedHeight = (used - lastRowSavingsDp).coerceAtLeast(0)
    val showMoreRow = available - usedHeight >= moreDp
    return WidgetFit(shown, extra, showMoreRow)
}

fun widgetTitleMaxWidthDp(
    widgetWidthDp: Int,
    hasMascotPad: Boolean,
    badgeText: String?,
    extraWidthMarginDp: Int = 0,
    fontScale: Float = 1f,
): Int {
    val effectiveWidth = if (widgetWidthDp > 0) widgetWidthDp else 240
    val mascotPad = if (hasMascotPad) 52 else 0
    val avail = (effectiveWidth - 28 - mascotPad - 28 - 4 - extraWidthMarginDp).coerceAtLeast(60)
    if (badgeText == null) return avail
    var textWidth = 0
    for (ch in badgeText) textWidth += if (ch.code > 0x7F) 11 else 6
    val scale = fontScale.coerceIn(1f, 1.35f)
    val scaledTextWidth = if (scale == 1f) textWidth else kotlin.math.ceil(textWidth * scale).toInt()
    val badgeTotal = scaledTextWidth + 18
    return (avail - badgeTotal).coerceAtLeast(52)
}

fun clampedDate(year: Int, month: Int, day: Int): LocalDate {
    val last = YearMonth.of(year, month).lengthOfMonth()
    return LocalDate.of(year, month, minOf(day, last))
}

fun validMonthDay(month: Int, day: Int): Boolean {
    if (month !in 1..12 || day !in 1..31) return false
    val max = when (month) {
        2 -> 29
        4, 6, 9, 11 -> 30
        else -> 31
    }
    return day <= max
}

fun nextOnOrAfter(today: LocalDate, month: Int, day: Int): LocalDate {
    val thisYear = clampedDate(today.year, month, day)
    return if (!thisYear.isBefore(today)) thisYear else clampedDate(today.year + 1, month, day)
}

fun upcomingWeekday(today: LocalDate, target: DayOfWeek, extraWeeks: Int): LocalDate {
    var date = today.plusDays(1)
    while (date.dayOfWeek != target) date = date.plusDays(1)
    if (extraWeeks > 0) date = date.plusWeeks(extraWeeks.toLong())
    return date
}

fun thisWeekday(today: LocalDate, target: DayOfWeek): LocalDate {
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return monday.plusDays((target.value - DayOfWeek.MONDAY.value).toLong())
}

fun shortWeekday(date: LocalDate): String = when (date.dayOfWeek) {
    DayOfWeek.MONDAY -> "周一"
    DayOfWeek.TUESDAY -> "周二"
    DayOfWeek.WEDNESDAY -> "周三"
    DayOfWeek.THURSDAY -> "周四"
    DayOfWeek.FRIDAY -> "周五"
    DayOfWeek.SATURDAY -> "周六"
    DayOfWeek.SUNDAY -> "周日"
}

fun weekdayName(date: LocalDate): String = when (date.dayOfWeek) {
    DayOfWeek.MONDAY -> "星期一"
    DayOfWeek.TUESDAY -> "星期二"
    DayOfWeek.WEDNESDAY -> "星期三"
    DayOfWeek.THURSDAY -> "星期四"
    DayOfWeek.FRIDAY -> "星期五"
    DayOfWeek.SATURDAY -> "星期六"
    DayOfWeek.SUNDAY -> "星期日"
}

fun monthDay(date: LocalDate): String = "${date.monthValue}月${date.dayOfMonth}日"

fun fullDate(date: LocalDate, today: LocalDate = date): String {
    val body = "${monthDay(date)} ${weekdayName(date)}"
    return if (date.year != today.year) "${date.year}年$body" else body
}

fun shortDate(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "今天"
    today.minusDays(1) -> "昨天"
    today.plusDays(1) -> "明天"
    today.plusDays(2) -> "后天"
    else -> {
        val body = monthDay(date)
        if (date.year != today.year) "${date.year}年$body" else body
    }
}

enum class DayPart(val label: String) {
    MORNING("上午"),
    AFTERNOON("下午"),
    EVENING("晚上"),
}

fun dayPart(minutes: Int): DayPart = when {
    minutes < 12 * 60 -> DayPart.MORNING
    minutes < 18 * 60 -> DayPart.AFTERNOON
    else -> DayPart.EVENING
}

data class TodayGroup(val label: String?, val indexes: List<Int>)

fun todayGroups(minutes: List<Int?>): List<TodayGroup> {
    val groups = ArrayList<TodayGroup>()
    val untimed = minutes.indices.filter { minutes[it] == null }
    if (untimed.isNotEmpty()) groups += TodayGroup(null, untimed)
    for (part in DayPart.entries) {
        val indexes = minutes.indices
            .filter { minutes[it]?.let(::dayPart) == part }
            .sortedBy { minutes[it] }
        if (indexes.isNotEmpty()) groups += TodayGroup(part.label, indexes)
    }
    return groups
}

fun upcomingHeading(date: LocalDate, today: LocalDate): String {
    if (date == today.plusDays(1)) return "明天"
    val body = "${monthDay(date)} ${shortWeekday(date)}"
    return if (date.year != today.year) "${date.year}年$body" else body
}

fun overdueLabel(repeat: Repeat, due: LocalDate?, today: LocalDate): String? {
    if (repeat != Repeat.ONCE || due == null || !due.isBefore(today)) return null
    return shortDate(due, today)
}

fun listSubtitle(subtitle: String?, timeLabel: String?): String? {
    if (subtitle == null) return null
    if (timeLabel == null) return subtitle
    if (subtitle == timeLabel) return null
    val suffix = " · $timeLabel"
    return if (subtitle.endsWith(suffix)) subtitle.removeSuffix(suffix).ifBlank { null } else subtitle
}

enum class OnceMove(val label: String) {
    TONIGHT("今晚"),
    TOMORROW("明天"),
    WEEKEND("周末"),
    NEXT_WEEK("下周"),
}

fun availableMoves(now: LocalTime): List<OnceMove> = buildList {
    if (now < LocalTime.of(20, 0)) add(OnceMove.TONIGHT)
    add(OnceMove.TOMORROW)
    add(OnceMove.WEEKEND)
    add(OnceMove.NEXT_WEEK)
}

fun availableMovesFor(
    now: LocalTime,
    today: LocalDate,
    currentDue: LocalDate?,
    currentMinutes: Int?,
): List<OnceMove> = availableMoves(now).filter { move ->
    val (targetDue, targetMinutes) = moveTarget(today, move)
    !(targetDue == currentDue && (targetMinutes == null || targetMinutes == currentMinutes))
}

fun moveTarget(today: LocalDate, move: OnceMove): Pair<LocalDate, Int?> = when (move) {
    OnceMove.TONIGHT -> today to 20 * 60
    OnceMove.TOMORROW -> today.plusDays(1) to null
    OnceMove.WEEKEND -> upcomingWeekday(today, DayOfWeek.SATURDAY, 0) to null
    OnceMove.NEXT_WEEK -> upcomingWeekday(today, DayOfWeek.MONDAY, 0) to null
}

fun remindsOn(draft: Draft, day: LocalDate): Boolean = when (draft.repeat) {
    Repeat.DAILY -> true
    Repeat.WEEKLY -> {
        val mask = draft.weekdays?.takeIf { it != 0 }
        mask == null || hasWeekday(mask, day.dayOfWeek)
    }
    Repeat.ONCE -> draft.dueDate == null || draft.dueDate == day
    Repeat.YEARLY -> {
        val month = draft.month ?: return false
        val dayOfMonth = draft.day ?: return false
        clampedDate(day.year, month, dayOfMonth) == day
    }
}

fun nextReminder(
    draft: Draft,
    today: LocalDate,
    nowMinutes: Int,
    periodDone: Boolean,
    yearDone: Boolean,
): LocalDateTime? {
    val minutes = draft.minutes ?: return null
    fun at(date: LocalDate) = date.atTime(minutes / 60, minutes % 60)
    return when (draft.repeat) {
        Repeat.ONCE -> {
            val due = draft.dueDate
            when {
                periodDone -> null
                due == null -> if (minutes > nowMinutes) at(today) else null
                due.isBefore(today) -> null
                due == today -> if (minutes > nowMinutes) at(today) else null
                else -> at(due)
            }
        }
        Repeat.DAILY -> if (!periodDone && minutes > nowMinutes) at(today) else at(today.plusDays(1))
        Repeat.WEEKLY -> {
            val mask = draft.weekdays?.takeIf { it != 0 }
            if (mask == null) {
                val tomorrow = today.plusDays(1)
                when {
                    !periodDone && minutes > nowMinutes -> at(today)
                    !periodDone && tomorrow.dayOfWeek != DayOfWeek.MONDAY -> at(tomorrow)
                    else -> at(nextWeekStart(today))
                }
            } else {
                val includeToday = !periodDone && hasWeekday(mask, today.dayOfWeek) && minutes > nowMinutes
                val date = if (includeToday) today else nextWeekday(today, mask, includeToday = false)
                date?.let(::at)
            }
        }
        Repeat.YEARLY -> {
            val month = draft.month ?: return null
            val day = draft.day ?: return null
            val thisYear = clampedDate(today.year, month, day)
            val target = when {
                !yearDone && thisYear.isAfter(today) -> thisYear
                !yearDone && thisYear == today && minutes > nowMinutes -> thisYear
                else -> clampedDate(today.year + 1, month, day)
            }
            at(target)
        }
    }
}

fun nextUncompletedReminder(
    draft: Draft,
    today: LocalDate,
    nowMinutes: Int,
    completedOccurrences: Set<String>,
): LocalDateTime? {
    val periodDone = occurrenceKey(draft.repeat, today, draft.weekdays) in completedOccurrences
    val yearDone = today.year.toString() in completedOccurrences
    val initial = nextReminder(draft, today, nowMinutes, periodDone, yearDone) ?: return null
    if (completedOccurrences.isEmpty()) return initial
    var date = initial.toLocalDate()
    when (draft.repeat) {
        Repeat.ONCE -> if ("once" in completedOccurrences) return null
        Repeat.DAILY -> {
            var steps = 0
            while (steps < 366 && date.toString() in completedOccurrences) {
                date = date.plusDays(1)
                steps++
            }
        }
        Repeat.WEEKLY -> {
            val mask = draft.weekdays?.takeIf { it != 0 }
            var steps = 0
            if (mask != null) {
                while (steps < 52 && date.toString() in completedOccurrences) {
                    date = nextWeekday(date, mask, includeToday = false) ?: return null
                    steps++
                }
            } else {
                while (steps < 52 && weekKey(date) in completedOccurrences) {
                    date = nextWeekStart(date)
                    steps++
                }
            }
        }
        Repeat.YEARLY -> {
            val month = draft.month ?: return initial
            val day = draft.day ?: return initial
            var steps = 0
            while (steps < 10 && date.year.toString() in completedOccurrences) {
                date = clampedDate(date.year + 1, month, day)
                steps++
            }
        }
    }
    return date.atTime(initial.toLocalTime())
}

fun matchesQuery(title: String, notes: String, query: String, categoryLabel: String? = null): Boolean {
    val text = query.trim()
    if (text.isEmpty()) return false
    return title.contains(text, ignoreCase = true) ||
        notes.contains(text, ignoreCase = true) ||
        categoryLabel?.contains(text, ignoreCase = true) == true
}
