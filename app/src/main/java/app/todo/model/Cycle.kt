package app.todo.model

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

data class PeriodSpan(val start: LocalDate, val end: LocalDate?)

data class CycleSettings(
    val cycleLength: Int = 28,
    val periodLength: Int = 5,
    val remindDaysBefore: Int = 1,
    val remindMinutes: Int = 9 * 60,
    val ovulationRemind: Boolean = false,
)

data class CycleProjection(
    val hasRecord: Boolean,
    val inPeriod: Boolean,
    val periodOpen: Boolean,
    val periodDay: Int?,
    val nextStart: LocalDate?,
    val predictedEnd: LocalDate?,
    val daysUntil: Int?,
    val cycleLength: Int,
    val periodLength: Int,
    val ovulation: LocalDate?,
    val fertileStart: LocalDate?,
    val fertileEnd: LocalDate?,
    val actual: Set<LocalDate>,
    val predicted: Set<LocalDate>,
)

data class CycleAlarm(val at: LocalDateTime, val text: String)

fun PeriodSpan.dates(today: LocalDate): Set<LocalDate> {
    val last = when {
        end == null -> if (start.isAfter(today)) return emptySet() else today
        end.isBefore(start) -> return emptySet()
        else -> end
    }
    if (last.isBefore(start)) return emptySet()
    val until = if (last.isAfter(today)) today else last
    if (until.isBefore(start)) return emptySet()
    val days = LinkedHashSet<LocalDate>()
    var cursor = start
    while (!cursor.isAfter(until)) {
        days += cursor
        cursor = cursor.plusDays(1)
    }
    return days
}

fun expandPeriods(spans: List<PeriodSpan>, today: LocalDate): Set<LocalDate> =
    spans.flatMap { it.dates(today) }.toSet()

fun collapsePeriods(days: Set<LocalDate>, open: Boolean, today: LocalDate): List<PeriodSpan> {
    val sorted = days.filter { !it.isAfter(today) }.sorted()
    if (sorted.isEmpty()) return emptyList()
    val result = ArrayList<PeriodSpan>()
    var start = sorted.first()
    var previous = start
    fun emit(end: LocalDate) {
        result += if (open && end == today) PeriodSpan(start, null) else PeriodSpan(start, end)
    }
    for (index in 1..sorted.lastIndex) {
        val day = sorted[index]
        if (day == previous.plusDays(1)) {
            previous = day
        } else {
            emit(previous)
            start = day
            previous = day
        }
    }
    emit(previous)
    return result
}

fun startPeriod(spans: List<PeriodSpan>, today: LocalDate): List<PeriodSpan> {
    val covering = spans.firstOrNull { today in it.dates(today) }
    if (covering != null) {
        if (covering.end == null) return spans
        return spans.map { if (it == covering) it.copy(end = null) else it }
    }
    return (spans + PeriodSpan(today, null)).sortedBy { it.start }
}

fun endPeriod(spans: List<PeriodSpan>, today: LocalDate): List<PeriodSpan> {
    val open = spans.firstOrNull { it.end == null && !it.start.isAfter(today) } ?: return spans
    val end = if (today.isBefore(open.start)) open.start else today
    return spans.map { if (it == open) it.copy(end = end) else it }
}

fun togglePeriodDay(spans: List<PeriodSpan>, day: LocalDate, today: LocalDate): List<PeriodSpan> {
    if (day.isAfter(today)) return spans
    val days = expandPeriods(spans, today).toMutableSet()
    val removing = day in days
    if (removing) days.remove(day) else days.add(day)
    val wasOpen = spans.any { it.end == null && !it.start.isAfter(today) }
    val open = wasOpen && today in days && !(removing && day == today)
    return collapsePeriods(days, open, today)
}

fun projectCycle(spans: List<PeriodSpan>, settings: CycleSettings, today: LocalDate): CycleProjection {
    val cycleLength = averageCycle(spans, settings.cycleLength)
    val periodLength = averagePeriod(spans, settings.periodLength)
    val actual = expandPeriods(spans, today)
    val current = spans.filter { today in it.dates(today) }.maxByOrNull { it.start }
    val inPeriod = current != null
    val periodOpen = current?.end == null
    val periodDay = current?.let { ChronoUnit.DAYS.between(it.start, today).toInt() + 1 }
    val last = spans.maxByOrNull { it.start }
    if (last == null) {
        return CycleProjection(
            hasRecord = false,
            inPeriod = false,
            periodOpen = false,
            periodDay = null,
            nextStart = null,
            predictedEnd = null,
            daysUntil = null,
            cycleLength = cycleLength,
            periodLength = periodLength,
            ovulation = null,
            fertileStart = null,
            fertileEnd = null,
            actual = emptySet(),
            predicted = emptySet(),
        )
    }
    val nextStart = last.start.plusDays(cycleLength.toLong())
    val daysUntil = ChronoUnit.DAYS.between(today, nextStart).toInt()
    val predictedEnd = current?.start?.plusDays((periodLength - 1).toLong())
    val predicted = LinkedHashSet<LocalDate>()
    if (inPeriod) {
        val end = predictedEnd
        if (end != null && end.isAfter(today)) {
            var cursor = today.plusDays(1)
            while (!cursor.isAfter(end)) {
                predicted += cursor
                cursor = cursor.plusDays(1)
            }
        }
    } else if (daysUntil < 0) {
        repeat(periodLength) { offset -> predicted += today.plusDays(offset.toLong()) }
    } else {
        repeat(periodLength) { offset -> predicted += nextStart.plusDays(offset.toLong()) }
    }
    predicted.removeAll(actual)
    val ovulation = nextStart.minusDays(14)
    val fertileStart = ovulation.minusDays(5)
    val fertileEnd = ovulation.plusDays(4)
    return CycleProjection(
        hasRecord = true,
        inPeriod = inPeriod,
        periodOpen = periodOpen,
        periodDay = periodDay,
        nextStart = nextStart,
        predictedEnd = predictedEnd,
        daysUntil = daysUntil,
        cycleLength = cycleLength,
        periodLength = periodLength,
        ovulation = ovulation,
        fertileStart = fertileStart,
        fertileEnd = fertileEnd,
        actual = actual,
        predicted = predicted,
    )
}

fun cycleHomeLabel(projection: CycleProjection): String {
    if (!projection.hasRecord) return "经期"
    if (projection.inPeriod) return "经期 · 第 ${projection.periodDay} 天"
    val days = projection.daysUntil ?: return "经期"
    return when {
        days < 0 -> "经期 · 推迟 ${-days} 天"
        days == 0 -> "经期 · 今天可能开始"
        else -> "经期 · 还有 $days 天"
    }
}

fun cycleStatusTitle(projection: CycleProjection): String = when {
    !projection.hasRecord -> "还没有记录"
    projection.inPeriod -> "第 ${projection.periodDay} 天"
    projection.daysUntil == null -> "还没有记录"
    projection.daysUntil < 0 -> "推迟 ${-projection.daysUntil} 天"
    projection.daysUntil == 0 -> "可能今天开始"
    else -> "还有 ${projection.daysUntil} 天"
}

fun cycleStatusDetail(projection: CycleProjection, today: LocalDate): String {
    if (!projection.hasRecord) return "记下开始之后，会按周期提醒"
    if (projection.inPeriod) {
        val end = projection.predictedEnd ?: return "进行中"
        return when {
            end.isBefore(today) -> "已超过预计的 ${projection.periodLength} 天"
            end == today -> "预计今天结束"
            else -> "预计 ${monthDay(end)} ${shortWeekday(end)} 结束"
        }
    }
    val start = projection.nextStart ?: return "记下开始之后，会按周期提醒"
    return if ((projection.daysUntil ?: 0) < 0) {
        "原定 ${monthDay(start)} ${shortWeekday(start)}"
    } else {
        "预计 ${monthDay(start)} ${shortWeekday(start)} 开始"
    }
}

fun fertileLine(projection: CycleProjection, today: LocalDate): String? {
    val start = projection.fertileStart ?: return null
    val end = projection.fertileEnd ?: return null
    if (projection.inPeriod || end.isBefore(today)) return null
    return "易孕期 ${monthDay(start)} – ${monthDay(end)}"
}

fun periodRecordLabel(span: PeriodSpan, today: LocalDate): String {
    val end = span.end
    val last = end ?: today
    val length = ChronoUnit.DAYS.between(span.start, last).toInt() + 1
    val range = if (end == null || end == span.start) monthDay(span.start) else "${monthDay(span.start)} – ${monthDay(end)}"
    val tail = if (end == null) "进行中" else "$length 天"
    return "$range · $tail"
}

fun pendingCycleAlarms(
    projection: CycleProjection,
    settings: CycleSettings,
    now: LocalDateTime,
): List<CycleAlarm> {
    val hour = settings.remindMinutes / 60
    val minute = settings.remindMinutes % 60
    fun stamp(date: LocalDate) = date.atTime(hour, minute)
    fun keep(date: LocalDate) = !stamp(date).isBefore(now.minusMinutes(90))
    val alarms = ArrayList<CycleAlarm>()
    val start = projection.nextStart
    val days = projection.daysUntil
    if (start != null && days != null && days >= 0) {
        val advance = start.minusDays(settings.remindDaysBefore.toLong())
        if (keep(advance)) {
            val text = if (advance == start) "今天可能是经期开始" else "经期可能在 ${monthDay(start)} 开始"
            alarms += CycleAlarm(stamp(advance), text)
        } else if (settings.remindDaysBefore > 0 && keep(start)) {
            alarms += CycleAlarm(stamp(start), "今天可能是经期开始")
        }
    }
    val periodEnd = projection.predictedEnd
    if (projection.periodOpen && periodEnd != null && keep(periodEnd)) {
        alarms += CycleAlarm(stamp(periodEnd), "今天可能是经期结束")
    }
    val ovulation = projection.ovulation
    if (settings.ovulationRemind && ovulation != null && ovulation !in projection.actual && keep(ovulation)) {
        alarms += CycleAlarm(stamp(ovulation), "今天是排卵日")
    }
    return alarms.sortedBy { it.at }
}

fun nextCycleAlarm(
    projection: CycleProjection,
    settings: CycleSettings,
    now: LocalDateTime,
): CycleAlarm? = pendingCycleAlarms(projection, settings, now).firstOrNull { it.at.isAfter(now) }

fun matchingCycleAlarm(
    projection: CycleProjection,
    settings: CycleSettings,
    firedAt: LocalDateTime,
): CycleAlarm? = pendingCycleAlarms(projection, settings, firedAt)
    .filter { abs(ChronoUnit.MINUTES.between(it.at, firedAt)) <= 90 }
    .minByOrNull { abs(ChronoUnit.MINUTES.between(it.at, firedAt)) }

private fun averageCycle(spans: List<PeriodSpan>, fallback: Int): Int {
    val gaps = spans.map { it.start }.sorted().zipWithNext { earlier, later ->
        ChronoUnit.DAYS.between(earlier, later).toInt()
    }.filter { it in 15..90 }.takeLast(6)
    if (gaps.isEmpty()) return fallback.coerceIn(15, 90)
    return ((gaps.sum() + gaps.size / 2) / gaps.size).coerceIn(15, 90)
}

private fun averagePeriod(spans: List<PeriodSpan>, fallback: Int): Int {
    val lengths = spans.mapNotNull { span ->
        val end = span.end ?: return@mapNotNull null
        (ChronoUnit.DAYS.between(span.start, end).toInt() + 1).takeIf { it in 1..15 }
    }.takeLast(6)
    if (lengths.isEmpty()) return fallback.coerceIn(1, 15)
    return ((lengths.sum() + lengths.size / 2) / lengths.size).coerceIn(1, 15)
}
