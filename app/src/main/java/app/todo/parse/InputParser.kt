package app.todo.parse

import app.todo.model.Category
import app.todo.model.Draft
import app.todo.model.Repeat
import app.todo.model.clockLabel
import app.todo.model.fullDate
import app.todo.model.occursOnToday
import app.todo.model.nextOnOrAfter
import app.todo.model.thisWeekday
import app.todo.model.upcomingWeekday
import app.todo.model.validMonthDay
import app.todo.model.weekdayBit
import app.todo.model.weekdayRange
import app.todo.model.weekdaysLabel
import java.time.DayOfWeek
import java.time.LocalDate

object InputParser {
    private val fillers = listOf("不要忘记", "别忘记", "别忘了", "要记得", "记得")
    private val yearlyRegex = Regex(
        "每年\\s*([0-9]{1,2}|[零一二三四五六七八九十两]{1,3})\\s*月\\s*([0-9]{1,2}|[零一二三四五六七八九十两]{1,3})\\s*(?:日|号)?",
    )
    private val weekRegex = Regex("(?<!每)(下下|下一个|下个|本|这|下)?(星期|礼拜|周)([一二三四五六日天])")
    private val shortPeriodPointRegex = Regex("(今|明)(早|晚)(?=\\s*(?:[0-9]{1,2}|[零一二三四五六七八九十两]{1,3})\\s*点)")
    private val shortPeriodClockRegex = Regex("(今|明)(早|晚)(?=\\s*(?:[01]?\\d|2[0-3])\\s*[:：]\\s*[0-5]\\d)")
    private val shortPeriodBareRegex = Regex("(今|明)(早|晚)")
    private val relativeRegex = Regex("今天|明天|后天")
    private val monthDayRegex = Regex(
        "([0-9]{1,2}|[零一二三四五六七八九十两]{1,3})月([0-9]{1,2}|[零一二三四五六七八九十两]{1,3})(?:日|号)",
    )
    private val clockRegex = Regex("(?:(凌晨|早上|早晨|上午|中午|下午|晚上|傍晚|夜里)\\s*)?(?<![0-9])([01]?\\d|2[0-3])\\s*[:：]\\s*([0-5]\\d)")
    private val pointRegex = Regex(
        "(凌晨|早上|早晨|上午|中午|下午|晚上|傍晚|夜里)?\\s*([0-9]{1,2}|[零一二三四五六七八九十两]{1,3})\\s*点\\s*(半|([0-9]{1,2}|[零一二三四五六七八九十两]{1,3})\\s*分?)?",
    )

    fun parse(raw: String, today: LocalDate, chip: Repeat): Draft? {
        val original = raw.trim().replace(Regex("[ \\t]+"), " ")
        if (original.isEmpty()) return null
        val extracted = extract(original, today, chip)
        val timed = extractTime(extracted.remainder)
        val categorized = extractCategory(timed.first)
        val cleaned = cleanTitle(categorized.first)
        val title = when {
            cleaned.isNotEmpty() -> cleaned
            extracted.repeat == Repeat.YEARLY && extracted.month != null && extracted.day != null ->
                "${extracted.month}月${extracted.day}日"
            timed.second != null -> clockLabel(timed.second!!)
            categorized.second != null -> categorized.second!!.label
            extracted.repeat == Repeat.WEEKLY && extracted.weekdays != null -> weekdaysLabel(extracted.weekdays)
            else -> return null
        }
        val dueDate = when {
            extracted.repeat != Repeat.ONCE -> null
            extracted.dueDate != null -> extracted.dueDate
            timed.second != null -> today
            else -> null
        }
        return Draft(
            title = title,
            repeat = extracted.repeat,
            dueDate = dueDate,
            month = if (extracted.repeat == Repeat.YEARLY) extracted.month else null,
            day = if (extracted.repeat == Repeat.YEARLY) extracted.day else null,
            minutes = timed.second,
            category = categorized.second,
            weekdays = if (extracted.repeat == Repeat.WEEKLY) extracted.weekdays else null,
        )
    }

    fun marks(raw: String): List<IntRange> {
        if (raw.isEmpty()) return emptyList()
        val chars = raw.toCharArray()
        val found = ArrayList<IntRange>()
        fun blank(range: IntRange) {
            if (range.first < 0 || range.last >= chars.size) return
            found += range
            for (index in range) chars[index] = ' '
        }
        fun current() = String(chars)

        var dated = false
        yearlyRegex.find(current())?.let { match ->
            val month = parseNumber(match.groupValues[1])
            val day = parseNumber(match.groupValues[2])
            if (month != null && day != null && validMonthDay(month, day)) {
                blank(match.range)
                dated = true
            }
        }
        if (!dated && (current().contains("每天") || current().contains("每日"))) {
            Regex("每天|每日").findAll(current()).toList().forEach { blank(it.range) }
            dated = true
        }
        if (!dated) {
            weeklyMark(current())?.let {
                blank(it)
                dated = true
            }
        }
        if (!dated) {
            val text = current()
            val week = weekRegex.find(text)
            val shortPeriod = shortPeriodPointRegex.find(text)
                ?: shortPeriodClockRegex.find(text)
                ?: shortPeriodBareRegex.find(text)
            val relative = relativeRegex.find(text)
            val monthDay = monthDayRegex.find(text)?.takeIf { match ->
                val month = parseNumber(match.groupValues[1])
                val day = parseNumber(match.groupValues[2])
                month != null && day != null && validMonthDay(month, day)
            }
            when {
                week != null -> blank(week.range)
                shortPeriod != null -> blank(shortPeriod.range)
                relative != null -> blank(relative.range)
                monthDay != null -> blank(monthDay.range)
            }
        }
        earliestTime(current())?.let(::blank)
        categoryRegex.find(current())?.let { blank(it.range) }
        return found.sortedBy { it.first }
    }

    private fun weeklyMark(text: String): IntRange? {
        weeklyRangeRegex.find(text)?.let { return it.range }
        weeklyListRegex.find(text)?.let { match ->
            val token = match.groupValues[1]
            val mask = if (token.startsWith("末")) {
                1
            } else {
                token.count { it in "一二三四五六日天" }
            }
            if (mask != 0) return match.range
        }
        return bareWeeklyRegex.find(text)?.range
    }

    private fun earliestTime(text: String): IntRange? {
        val ranges = ArrayList<IntRange>()
        clockRegex.findAll(text).forEach { match ->
            val period = match.groupValues[1].ifEmpty { null }
            val hour = match.groupValues[2].toIntOrNull() ?: return@forEach
            val minute = match.groupValues[3].toIntOrNull() ?: return@forEach
            if (applyPeriod(period, hour) != null && minute in 0..59) ranges += match.range
        }
        pointRegex.findAll(text).forEach { match ->
            val hour = parseNumber(match.groupValues[2]) ?: return@forEach
            val minute = when (match.groupValues[3]) {
                "" -> 0
                "半" -> 30
                else -> parseNumber(match.groupValues[4]) ?: return@forEach
            }
            if (applyPeriod(match.groupValues[1].ifEmpty { null }, hour) != null && minute in 0..59) {
                ranges += match.range
            }
        }
        return ranges.minByOrNull { it.first }?.let { range ->
            var start = range.first
            var end = range.last
            while (start <= end && text[start].isWhitespace()) start++
            while (end >= start && text[end].isWhitespace()) end--
            if (start > end) null else start..end
        }
    }

    fun placement(draft: Draft, today: LocalDate): String? {
        if (occursOnToday(draft, today)) return null
        return when (draft.repeat) {
            Repeat.DAILY -> null
            Repeat.WEEKLY -> draft.weekdays?.let { "已放到 ${weekdaysLabel(it)}" }
            Repeat.ONCE -> draft.dueDate?.let { "已放到 ${fullDate(it, today)}" }
            Repeat.YEARLY -> "已放到 每年${draft.month}月${draft.day}日"
        }
    }

    private data class Extracted(
        val remainder: String,
        val repeat: Repeat,
        val dueDate: LocalDate?,
        val month: Int?,
        val day: Int?,
        val weekdays: Int? = null,
    )

    private fun extract(text: String, today: LocalDate, chip: Repeat): Extracted {
        yearlyRegex.find(text)?.let { match ->
            val month = parseNumber(match.groupValues[1])
            val day = parseNumber(match.groupValues[2])
            if (month != null && day != null && validMonthDay(month, day)) {
                return Extracted(
                    remainder = text.removeRange(match.range),
                    repeat = Repeat.YEARLY,
                    dueDate = null,
                    month = month,
                    day = day,
                )
            }
        }

        if (text.contains("每天") || text.contains("每日")) {
            return Extracted(
                remainder = text.replace("每天", " ").replace("每日", " "),
                repeat = Repeat.DAILY,
                dueDate = null,
                month = null,
                day = null,
            )
        }

        extractWeekly(text)?.let { return it }

        weekRegex.find(text)?.let { match ->
            val dow = dayOfWeek(match.groupValues[3])
            val due = when (match.groupValues[1]) {
                "本", "这" -> thisWeekday(today, dow)
                "下下" -> upcomingWeekday(today, dow, extraWeeks = 1)
                else -> upcomingWeekday(today, dow, extraWeeks = 0)
            }
            return Extracted(
                remainder = text.removeRange(match.range),
                repeat = Repeat.ONCE,
                dueDate = due,
                month = null,
                day = null,
            )
        }

        shortPeriodPointRegex.find(text)?.let { match ->
            val due = if (match.groupValues[1] == "今") today else today.plusDays(1)
            val period = if (match.groupValues[2] == "早") "早上" else "晚上"
            return Extracted(
                remainder = text.replaceRange(match.range, period),
                repeat = Repeat.ONCE,
                dueDate = due,
                month = null,
                day = null,
            )
        }

        shortPeriodClockRegex.find(text)?.let { match ->
            val due = if (match.groupValues[1] == "今") today else today.plusDays(1)
            val period = if (match.groupValues[2] == "早") "早上" else "晚上"
            return Extracted(
                remainder = text.replaceRange(match.range, period),
                repeat = Repeat.ONCE,
                dueDate = due,
                month = null,
                day = null,
            )
        }

        shortPeriodBareRegex.find(text)?.let { match ->
            val due = if (match.groupValues[1] == "今") today else today.plusDays(1)
            return Extracted(
                remainder = text.removeRange(match.range),
                repeat = Repeat.ONCE,
                dueDate = due,
                month = null,
                day = null,
            )
        }

        relativeRegex.find(text)?.let { match ->
            val due = when (match.value) {
                "今天" -> today
                "明天" -> today.plusDays(1)
                else -> today.plusDays(2)
            }
            return Extracted(
                remainder = text.removeRange(match.range),
                repeat = Repeat.ONCE,
                dueDate = due,
                month = null,
                day = null,
            )
        }

        monthDayRegex.find(text)?.let { match ->
            val month = parseNumber(match.groupValues[1])
            val day = parseNumber(match.groupValues[2])
            if (month != null && day != null && validMonthDay(month, day)) {
                return Extracted(
                    remainder = text.removeRange(match.range),
                    repeat = Repeat.ONCE,
                    dueDate = nextOnOrAfter(today, month, day),
                    month = null,
                    day = null,
                )
            }
        }

        return when (chip) {
            Repeat.YEARLY -> Extracted(text, Repeat.YEARLY, null, today.monthValue, today.dayOfMonth)
            Repeat.WEEKLY -> Extracted(text, Repeat.WEEKLY, null, null, null, null)
            else -> Extracted(text, chip, null, null, null)
        }
    }

    private val weeklyRangeRegex = Regex(
        "每(?:个)?(?:周|星期|礼拜)\\s*([一二三四五六日天])\\s*(?:到|至)\\s*(?:周|星期|礼拜)?\\s*([一二三四五六日天])",
    )
    private val weeklyListRegex = Regex(
        "每(?:个)?(?:周|星期|礼拜)\\s*(末|(?:[一二三四五六日天][、,，和与\\s]*)+)",
    )
    private val bareWeeklyRegex = Regex("每(?:个)?(?:周|星期|礼拜)")

    private fun extractWeekly(text: String): Extracted? {
        weeklyRangeRegex.find(text)?.let { match ->
            val mask = weekdayRange(dayOfWeek(match.groupValues[1]), dayOfWeek(match.groupValues[2]))
            return weeklyExtracted(text.removeRange(match.range), mask)
        }
        weeklyListRegex.find(text)?.let { match ->
            val token = match.groupValues[1]
            val mask = if (token.startsWith("末")) {
                weekdayBit(DayOfWeek.SATURDAY) or weekdayBit(DayOfWeek.SUNDAY)
            } else {
                token.mapNotNull { char ->
                    when (char) {
                        '一' -> DayOfWeek.MONDAY
                        '二' -> DayOfWeek.TUESDAY
                        '三' -> DayOfWeek.WEDNESDAY
                        '四' -> DayOfWeek.THURSDAY
                        '五' -> DayOfWeek.FRIDAY
                        '六' -> DayOfWeek.SATURDAY
                        '日', '天' -> DayOfWeek.SUNDAY
                        else -> null
                    }
                }.fold(0) { acc, day -> acc or weekdayBit(day) }
            }
            if (mask != 0) return weeklyExtracted(text.removeRange(match.range), mask)
        }
        bareWeeklyRegex.find(text)?.let { match ->
            return weeklyExtracted(text.removeRange(match.range), null)
        }
        return null
    }

    private fun weeklyExtracted(remainder: String, mask: Int?) = Extracted(
        remainder = remainder,
        repeat = Repeat.WEEKLY,
        dueDate = null,
        month = null,
        day = null,
        weekdays = mask,
    )

    private val categoryRegex = Regex("生活|游戏|牛马|其他")

    private fun extractCategory(text: String): Pair<String, Category?> {
        val match = categoryRegex.find(text) ?: return text to null
        val category = when (match.value) {
            "生活" -> Category.LIFE
            "游戏" -> Category.GAME
            "牛马" -> Category.WORK
            else -> Category.OTHER
        }
        return text.removeRange(match.range) to category
    }

    private data class TimeHit(val range: IntRange, val minutes: Int)

    private fun extractTime(text: String): Pair<String, Int?> {
        val hits = ArrayList<TimeHit>()
        clockRegex.findAll(text).forEach { match ->
            val period = match.groupValues[1].ifEmpty { null }
            val hour = match.groupValues[2].toIntOrNull() ?: return@forEach
            val minute = match.groupValues[3].toIntOrNull() ?: return@forEach
            val adjusted = applyPeriod(period, hour) ?: return@forEach
            if (minute in 0..59) hits += TimeHit(match.range, adjusted * 60 + minute)
        }
        pointRegex.findAll(text).forEach { match ->
            val hour = parseNumber(match.groupValues[2]) ?: return@forEach
            val minute = when (match.groupValues[3]) {
                "" -> 0
                "半" -> 30
                else -> parseNumber(match.groupValues[4]) ?: return@forEach
            }
            val adjusted = applyPeriod(match.groupValues[1].ifEmpty { null }, hour) ?: return@forEach
            if (minute in 0..59) hits += TimeHit(match.range, adjusted * 60 + minute)
        }
        val hit = hits.minByOrNull { it.range.first } ?: return text to null
        return text.removeRange(hit.range) to hit.minutes
    }

    private fun applyPeriod(period: String?, hour: Int): Int? {
        if (hour !in 0..23) return null
        val shifted = when (period) {
            null -> hour
            "凌晨" -> if (hour == 12) 0 else hour
            "早上", "早晨", "上午" -> hour
            "中午" -> if (hour in 1..4) hour + 12 else hour
            "下午" -> if (hour in 0..11) hour + 12 else hour
            "晚上", "傍晚", "夜里" -> when (hour) {
                in 1..11 -> hour + 12
                12 -> 0
                else -> hour
            }
            else -> hour
        }
        return shifted.takeIf { it in 0..23 }
    }

    private fun cleanTitle(input: String): String {
        var text = input
        for (filler in fillers) text = text.replace(filler, " ")
        text = text.replace(Regex("^[\\s,，。.!！、:：;；的]+"), "")
        text = text.replace(Regex("[\\s,，。.!！、:：;；]+$"), "")
        return text.replace(Regex("\\s+"), " ").trim()
    }

    private fun dayOfWeek(token: String): DayOfWeek = when (token) {
        "一" -> DayOfWeek.MONDAY
        "二" -> DayOfWeek.TUESDAY
        "三" -> DayOfWeek.WEDNESDAY
        "四" -> DayOfWeek.THURSDAY
        "五" -> DayOfWeek.FRIDAY
        "六" -> DayOfWeek.SATURDAY
        else -> DayOfWeek.SUNDAY
    }

    fun parseNumber(raw: String): Int? {
        if (raw.all { it.isDigit() }) return raw.toIntOrNull()
        val digits = mapOf(
            '零' to 0,
            '一' to 1,
            '二' to 2,
            '两' to 2,
            '三' to 3,
            '四' to 4,
            '五' to 5,
            '六' to 6,
            '七' to 7,
            '八' to 8,
            '九' to 9,
        )
        if (raw == "十") return 10
        if (raw.startsWith("十")) {
            val ones = digits[raw.getOrNull(1) ?: return null] ?: return null
            return if (raw.length == 2) 10 + ones else null
        }
        val ten = raw.indexOf('十')
        if (ten >= 0) {
            val tens = digits[raw.getOrNull(0) ?: return null] ?: return null
            if (ten != 1) return null
            val ones = if (ten == raw.lastIndex) 0 else digits[raw.getOrNull(ten + 1) ?: return null] ?: return null
            return if (raw.length == ten + 1 || raw.length == ten + 2) tens * 10 + ones else null
        }
        if (raw.length == 1) return digits[raw[0]]
        if (raw.length == 2 && raw[0] == '零') return digits[raw[1]]
        return null
    }
}
