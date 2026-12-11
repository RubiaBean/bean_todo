package app.todo.parse

import app.todo.model.Category
import app.todo.model.Repeat
import app.todo.model.weekdayBit
import app.todo.model.weekdayRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class InputParserTest {
    private val monday = LocalDate.of(2026, 11, 16)

    @Test
    fun weekdayStripsFillerAndUsesNextMonday() {
        val draft = InputParser.parse("周一记得带垃圾袋", monday, Repeat.ONCE)
        assertEquals("带垃圾袋", draft?.title)
        assertEquals(Repeat.ONCE, draft?.repeat)
        assertEquals(LocalDate.of(2026, 11, 23), draft?.dueDate)
    }

    @Test
    fun prefixedWeekdayMatchesBareWeekday() {
        val variants = listOf("下周一记得带垃圾袋", "下一个周一记得带垃圾袋", "下个周一记得带垃圾袋")
        for (input in variants) {
            val draft = InputParser.parse(input, monday, Repeat.ONCE)
            assertEquals(input, "带垃圾袋", draft?.title)
            assertEquals(input, LocalDate.of(2026, 11, 23), draft?.dueDate)
        }
    }

    @Test
    fun thisWeekMondayOnMondayIsToday() {
        val draft = InputParser.parse("本周一记得开会", monday, Repeat.ONCE)
        assertEquals("开会", draft?.title)
        assertEquals(monday, draft?.dueDate)
    }

    @Test
    fun wednesdayOnMondayIsThisWednesday() {
        val draft = InputParser.parse("周三交报告", monday, Repeat.DAILY)
        assertEquals("交报告", draft?.title)
        assertEquals(Repeat.ONCE, draft?.repeat)
        assertEquals(LocalDate.of(2026, 11, 18), draft?.dueDate)
    }

    @Test
    fun weekAfterNext() {
        val draft = InputParser.parse("下下周一交报告", monday, Repeat.ONCE)
        assertEquals(LocalDate.of(2026, 11, 30), draft?.dueDate)
        assertEquals("交报告", draft?.title)
    }

    @Test
    fun undatedOnce() {
        val draft = InputParser.parse("带垃圾袋", monday, Repeat.ONCE)
        assertEquals("带垃圾袋", draft?.title)
        assertEquals(Repeat.ONCE, draft?.repeat)
        assertNull(draft?.dueDate)
    }

    @Test
    fun dailyStripsFiller() {
        val draft = InputParser.parse("每天记得倒垃圾", monday, Repeat.ONCE)
        assertEquals("倒垃圾", draft?.title)
        assertEquals(Repeat.DAILY, draft?.repeat)
    }

    @Test
    fun yearlyDigitsAndChinese() {
        val digits = InputParser.parse("每年6月1日儿童节", monday, Repeat.ONCE)
        assertEquals("儿童节", digits?.title)
        assertEquals(Repeat.YEARLY, digits?.repeat)
        assertEquals(6, digits?.month)
        assertEquals(1, digits?.day)

        val chinese = InputParser.parse("每年六月一日儿童节", monday, Repeat.ONCE)
        assertEquals("儿童节", chinese?.title)
        assertEquals(6, chinese?.month)
        assertEquals(1, chinese?.day)
    }

    @Test
    fun yearlyHaoIsNotLeftInTheTitle() {
        val draft = InputParser.parse("每年1月2号回家", monday, Repeat.ONCE)
        assertEquals("回家", draft?.title)
        assertEquals(Repeat.YEARLY, draft?.repeat)
        assertEquals(1, draft?.month)
        assertEquals(2, draft?.day)
    }

    @Test
    fun monthDayHao() {
        val draft = InputParser.parse("1月2号回家", monday, Repeat.ONCE)
        assertEquals("回家", draft?.title)
        assertEquals(Repeat.ONCE, draft?.repeat)
        assertEquals(LocalDate.of(2027, 1, 2), draft?.dueDate)
    }

    @Test
    fun yearlyWithoutTitleUsesTheDate() {
        val draft = InputParser.parse("每年6月1日", monday, Repeat.ONCE)
        assertEquals("6月1日", draft?.title)
        assertEquals(6, draft?.month)
    }

    @Test
    fun yearlyChipDefaultsToToday() {
        val draft = InputParser.parse("儿童节", monday, Repeat.YEARLY)
        assertEquals("儿童节", draft?.title)
        assertEquals(Repeat.YEARLY, draft?.repeat)
        assertEquals(11, draft?.month)
        assertEquals(16, draft?.day)
    }

    @Test
    fun relativeDatesAndComma() {
        assertEquals(monday.plusDays(1), InputParser.parse("明天记得带垃圾袋", monday, Repeat.ONCE)?.dueDate)
        assertEquals("报告", InputParser.parse("今天的报告", monday, Repeat.ONCE)?.title)
        assertEquals(monday, InputParser.parse("今天的报告", monday, Repeat.ONCE)?.dueDate)
        val comma = InputParser.parse("周一，记得带垃圾袋", monday, Repeat.ONCE)
        assertEquals("带垃圾袋", comma?.title)
        assertEquals(LocalDate.of(2026, 11, 23), comma?.dueDate)
    }

    @Test
    fun monthDayWithoutYear() {
        val future = InputParser.parse("11月23日带垃圾袋", monday, Repeat.ONCE)
        assertEquals(LocalDate.of(2026, 11, 23), future?.dueDate)
        assertEquals("带垃圾袋", future?.title)

        val nextYear = InputParser.parse("1月1日跨年", monday, Repeat.ONCE)
        assertEquals(LocalDate.of(2027, 1, 1), nextYear?.dueDate)
    }

    @Test
    fun weeklyPhraseSetsWeekdays() {
        val mondayMeeting = InputParser.parse("每周一开会", monday, Repeat.ONCE)
        assertEquals("开会", mondayMeeting?.title)
        assertEquals(Repeat.WEEKLY, mondayMeeting?.repeat)
        assertEquals(weekdayBit(DayOfWeek.MONDAY), mondayMeeting?.weekdays)
        assertNull(mondayMeeting?.dueDate)

        val several = InputParser.parse("每周一三五练琴", monday, Repeat.ONCE)
        assertEquals("练琴", several?.title)
        assertEquals(
            weekdayBit(DayOfWeek.MONDAY) or weekdayBit(DayOfWeek.WEDNESDAY) or weekdayBit(DayOfWeek.FRIDAY),
            several?.weekdays,
        )

        val weekend = InputParser.parse("每周末看电影", monday, Repeat.ONCE)
        assertEquals("看电影", weekend?.title)
        assertEquals(weekdayBit(DayOfWeek.SATURDAY) or weekdayBit(DayOfWeek.SUNDAY), weekend?.weekdays)

        val workdays = InputParser.parse("每周一到周五上班", monday, Repeat.ONCE)
        assertEquals("上班", workdays?.title)
        assertEquals(weekdayRange(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), workdays?.weekdays)

        val chip = InputParser.parse("练琴", monday, Repeat.WEEKLY)
        assertEquals(Repeat.WEEKLY, chip?.repeat)
        assertNull(chip?.weekdays)
        val open = InputParser.parse("每周练琴", monday, Repeat.ONCE)
        assertEquals("练琴", open?.title)
        assertEquals(Repeat.WEEKLY, open?.repeat)
        assertNull(open?.weekdays)
        assertEquals("已放到 每周三", InputParser.placement(
            InputParser.parse("每周三交报告", monday, Repeat.ONCE)!!,
            monday,
        ))
    }

    @Test
    fun blankAndFillerOnlyAreRejected() {
        assertNull(InputParser.parse("   ", monday, Repeat.ONCE))
        assertNull(InputParser.parse("记得", monday, Repeat.ONCE))
        assertNull(InputParser.parse("周一记得", monday, Repeat.ONCE))
    }

    @Test
    fun plainTimeIsOptionalAndStrippedFromTheTitle() {
        val draft = InputParser.parse("8点开会", monday, Repeat.ONCE)
        assertEquals("开会", draft?.title)
        assertEquals(8 * 60, draft?.minutes)
        assertNull(InputParser.parse("带垃圾袋", monday, Repeat.ONCE)?.minutes)
    }

    @Test
    fun afternoonHalfHourAndDailyEvening() {
        val afternoon = InputParser.parse("下午3点半开会", monday, Repeat.ONCE)
        assertEquals("开会", afternoon?.title)
        assertEquals(15 * 60 + 30, afternoon?.minutes)

        val daily = InputParser.parse("每天晚上9点吃药", monday, Repeat.ONCE)
        assertEquals("吃药", daily?.title)
        assertEquals(Repeat.DAILY, daily?.repeat)
        assertEquals(21 * 60, daily?.minutes)
    }

    @Test
    fun clockTimeSurvivesYearlyAndWeekday() {
        val yearly = InputParser.parse("每年1月2号8:30回家", monday, Repeat.ONCE)
        assertEquals("回家", yearly?.title)
        assertEquals(Repeat.YEARLY, yearly?.repeat)
        assertEquals(1, yearly?.month)
        assertEquals(2, yearly?.day)
        assertEquals(8 * 60 + 30, yearly?.minutes)

        val weekday = InputParser.parse("周一8点交报告", monday, Repeat.ONCE)
        assertEquals("交报告", weekday?.title)
        assertEquals(LocalDate.of(2026, 11, 23), weekday?.dueDate)
        assertEquals(8 * 60, weekday?.minutes)
    }

    @Test
    fun chineseMinutesAndTimeOnlyTitle() {
        val draft = InputParser.parse("八点十五分开会", monday, Repeat.ONCE)
        assertEquals("开会", draft?.title)
        assertEquals(8 * 60 + 15, draft?.minutes)
        assertEquals("8:00", InputParser.parse("8点", monday, Repeat.ONCE)?.title)
    }

    @Test
    fun categoryWordsAreRecognized() {
        val game = InputParser.parse("每天晚上七点半游戏阴阳师", monday, Repeat.ONCE)
        assertEquals("阴阳师", game?.title)
        assertEquals(Repeat.DAILY, game?.repeat)
        assertEquals(19 * 60 + 30, game?.minutes)
        assertEquals(Category.GAME, game?.category)

        val life = InputParser.parse("生活倒垃圾", monday, Repeat.ONCE)
        assertEquals("倒垃圾", life?.title)
        assertEquals(Category.LIFE, life?.category)
        assertNull(life?.minutes)

        val work = InputParser.parse("牛马写周报", monday, Repeat.ONCE)
        assertEquals("写周报", work?.title)
        assertEquals(Category.WORK, work?.category)
    }

    @Test
    fun eveningTodoStaysOnToday() {
        val draft = InputParser.parse("每天晚上七点半吃药", monday, Repeat.ONCE)!!
        assertNull(InputParser.placement(draft, monday))
    }

    @Test
    fun placementMentionsTheFutureDate() {
        val draft = InputParser.parse("周一记得带垃圾袋", monday, Repeat.ONCE)!!
        assertEquals("已放到 11月23日 星期一", InputParser.placement(draft, monday))
        val today = InputParser.parse("带垃圾袋", monday, Repeat.ONCE)!!
        assertNull(InputParser.placement(today, monday))
    }

    @Test
    fun marksColorOnlyTheRecognizedParts() {
        assertEquals(listOf("明天", "8点"), slices("明天8点开会"))
        assertEquals(listOf("今晚", "8点"), slices("今晚8点开会"))
        assertEquals(listOf("每年1月2号"), slices("每年1月2号回家"))
        assertEquals(listOf("每周一", "游戏"), slices("每周一游戏"))
        assertEquals(listOf("下午3点半", "生活"), slices("下午3点半生活"))
        assertEquals(listOf("周一"), slices("周一记得带垃圾袋"))
    }

    @Test
    fun timeOnlyOnceDefaultsToTodayAndShortPeriodsResolve() {
        val eight = InputParser.parse("8点开会", monday, Repeat.ONCE)
        assertEquals(monday, eight?.dueDate)
        assertEquals(8 * 60, eight?.minutes)
        assertEquals("开会", eight?.title)

        val afternoon = InputParser.parse("下午3点半开会", monday, Repeat.ONCE)
        assertEquals(monday, afternoon?.dueDate)
        assertEquals(15 * 60 + 30, afternoon?.minutes)

        val clock = InputParser.parse("14:30开会", monday, Repeat.ONCE)
        assertEquals(monday, clock?.dueDate)
        assertEquals(14 * 60 + 30, clock?.minutes)

        val bareClock = InputParser.parse("8点", monday, Repeat.ONCE)
        assertEquals(monday, bareClock?.dueDate)
        assertEquals("8:00", bareClock?.title)

        val daily = InputParser.parse("8点吃药", monday, Repeat.DAILY)
        assertEquals(Repeat.DAILY, daily?.repeat)
        assertNull(daily?.dueDate)

        val tonight = InputParser.parse("今晚8点开会", monday, Repeat.ONCE)
        assertEquals(monday, tonight?.dueDate)
        assertEquals(20 * 60, tonight?.minutes)
        assertEquals("开会", tonight?.title)

        val tomorrowMorning = InputParser.parse("明早7点半跑步", monday, Repeat.ONCE)
        assertEquals(monday.plusDays(1), tomorrowMorning?.dueDate)
        assertEquals(7 * 60 + 30, tomorrowMorning?.minutes)
        assertEquals("跑步", tomorrowMorning?.title)

        val tomorrowNightClock = InputParser.parse("明晚20:30开会", monday, Repeat.ONCE)
        assertEquals(monday.plusDays(1), tomorrowNightClock?.dueDate)
        assertEquals(20 * 60 + 30, tomorrowNightClock?.minutes)
        assertEquals("开会", tomorrowNightClock?.title)
    }

    @Test
    fun periodPrefixedClocksBarePeriodsAndZeroMinutes() {
        val afternoonClock = InputParser.parse("下午3:30开会", monday, Repeat.ONCE)
        assertEquals(monday, afternoonClock?.dueDate)
        assertEquals(15 * 60 + 30, afternoonClock?.minutes)
        assertEquals("开会", afternoonClock?.title)

        val tonightClock = InputParser.parse("今晚8:30开会", monday, Repeat.ONCE)
        assertEquals(monday, tonightClock?.dueDate)
        assertEquals(20 * 60 + 30, tonightClock?.minutes)
        assertEquals("开会", tonightClock?.title)

        val zeroMinute = InputParser.parse("八点零五分开会", monday, Repeat.ONCE)
        assertEquals(monday, zeroMinute?.dueDate)
        assertEquals(8 * 60 + 5, zeroMinute?.minutes)
        assertEquals("开会", zeroMinute?.title)

        val tomorrowEvening = InputParser.parse("明晚开会", monday, Repeat.ONCE)
        assertEquals(monday.plusDays(1), tomorrowEvening?.dueDate)
        assertNull(tomorrowEvening?.minutes)
        assertEquals("开会", tomorrowEvening?.title)

        val tomorrowMorningBare = InputParser.parse("明早去体检", monday, Repeat.ONCE)
        assertEquals(monday.plusDays(1), tomorrowMorningBare?.dueDate)
        assertNull(tomorrowMorningBare?.minutes)
        assertEquals("去体检", tomorrowMorningBare?.title)

        val tonightBare = InputParser.parse("今晚散步", monday, Repeat.ONCE)
        assertEquals(monday, tonightBare?.dueDate)
        assertNull(tonightBare?.minutes)
        assertEquals("散步", tonightBare?.title)

        assertEquals(listOf("下午3:30"), slices("下午3:30开会"))
        assertEquals(listOf("今晚", "8:30"), slices("今晚8:30开会"))
        assertEquals(listOf("明晚"), slices("明晚开会"))
    }

    private fun slices(text: String) = InputParser.marks(text).map { text.substring(it) }
}
