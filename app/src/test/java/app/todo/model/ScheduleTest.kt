package app.todo.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class ScheduleTest {
    private val monday = LocalDate.of(2026, 11, 16)

    @Test
    fun nextMondaySkipsToday() {
        assertEquals(LocalDate.of(2026, 11, 23), upcomingWeekday(monday, DayOfWeek.MONDAY, 0))
        assertEquals(monday, thisWeekday(monday, DayOfWeek.MONDAY))
    }

    @Test
    fun onceOverdueStaysOnTodayAndFutureDoesNot() {
        val overdue = Draft("报告", Repeat.ONCE, monday.minusDays(2), null, null)
        val future = Draft("报告", Repeat.ONCE, monday.plusDays(2), null, null)
        val undated = Draft("报告", Repeat.ONCE, null, null, null)
        assertTrue(showsInWidget(overdue, monday))
        assertFalse(showsInWidget(future, monday))
        assertTrue(showsInWidget(undated, monday))
        assertEquals(monday.plusDays(2), upcomingDate(future, monday, completedThisYear = false))
    }

    @Test
    fun yearlyOnlyLandsOnThatDay() {
        val childrensDay = Draft("儿童节", Repeat.YEARLY, null, 6, 1)
        assertFalse(showsInWidget(childrensDay, monday))
        assertEquals(LocalDate.of(2027, 6, 1), upcomingDate(childrensDay, monday, completedThisYear = false))
        assertTrue(showsInWidget(childrensDay, LocalDate.of(2026, 6, 1)))
    }

    @Test
    fun timedDailyStaysHiddenUntilOneHourBefore() {
        val evening = Draft("吃药", Repeat.DAILY, null, null, null, minutes = 19 * 60 + 30)
        val morning = 10 * 60 + 30
        val reveal = 18 * 60 + 30
        assertFalse(showsInWidget(evening, monday, morning))
        assertTrue(showsInWidget(evening, monday, reveal))
        assertTrue(showsInWidget(evening, monday, 20 * 60))
        val overdue = Draft("报告", Repeat.ONCE, monday.minusDays(1), null, null, minutes = 19 * 60 + 30)
        assertTrue(showsInWidget(overdue, monday, morning))
        assertTrue(occursOnToday(evening, monday))
    }

    @Test
    fun completedRepeatShowsItsNextDate() {
        val daily = Draft("吃药", Repeat.DAILY, null, null, null)
        assertNull(upcomingDate(daily, monday, completedThisYear = false))
        assertEquals(monday.plusDays(1), upcomingDate(daily, monday, completedThisYear = false, completedToday = true))
        val birthday = Draft("生日", Repeat.YEARLY, null, 11, 16)
        assertNull(upcomingDate(birthday, monday, completedThisYear = false))
        assertEquals(LocalDate.of(2027, 11, 16), upcomingDate(birthday, monday, completedThisYear = true))
    }

    @Test
    fun weeklyLandsOnSelectedDaysAndThenTheNextOne() {
        val mask = weekdayBit(DayOfWeek.MONDAY) or weekdayBit(DayOfWeek.WEDNESDAY)
        val draft = Draft("练琴", Repeat.WEEKLY, null, null, null, weekdays = mask)
        assertTrue(occursOnToday(draft, monday))
        assertFalse(occursOnToday(draft, monday.plusDays(1)))
        assertNull(upcomingDate(draft, monday, completedThisYear = false))
        assertEquals(monday.plusDays(2), upcomingDate(draft, monday, completedThisYear = false, completedToday = true))
        assertEquals(monday.plusDays(2), upcomingDate(draft, monday.plusDays(1), completedThisYear = false))
        val open = Draft("练琴", Repeat.WEEKLY, null, null, null)
        assertTrue(occursOnToday(open, monday))
        assertTrue(occursOnToday(open, monday.plusDays(1)))
        assertNull(upcomingDate(open, monday, completedThisYear = false))
        assertEquals(monday.plusDays(7), upcomingDate(open, monday, completedThisYear = false, completedToday = true))
        assertEquals(weekKey(monday), occurrenceKey(Repeat.WEEKLY, monday))
        assertEquals(monday.toString(), occurrenceKey(Repeat.WEEKLY, monday, mask))
    }

    @Test
    fun widgetLeadCanWaitUntilTheTimeOrSeveralHours() {
        val evening = Draft("吃药", Repeat.DAILY, null, null, null, minutes = 19 * 60 + 30, widgetLeadMinutes = 0)
        assertFalse(showsInWidget(evening, monday, 18 * 60 + 30))
        assertTrue(showsInWidget(evening, monday, 19 * 60 + 30))
        val early = evening.copy(widgetLeadMinutes = 3 * 60)
        assertTrue(showsInWidget(early, monday, 16 * 60 + 30))
        assertFalse(showsInWidget(early, monday, 16 * 60))
    }

    @Test
    fun widgetDropsRowsThatWouldBeClipped() {
        assertEquals(2 to 0, widgetFit(0, 2))
        assertEquals(2 to 2, widgetFit(0, 4))
        assertEquals(4 to 0, widgetFit(400, 4))
        assertEquals(3 to 0, widgetFit(170, 3))
        assertEquals(2 to 4, widgetFit(170, 6))
        assertEquals(1 to 3, widgetFit(140, 4))
        assertEquals(3 to 0, widgetFit(140, 3, hasTabs = false))
        assertEquals(2 to 2, widgetFit(140, 4, hasTabs = false))
    }

    @Test
    fun leapDayClampsThenMovesToTheNextValidYear() {
        assertEquals(LocalDate.of(2028, 2, 29), nextOnOrAfter(LocalDate.of(2027, 3, 1), 2, 29))
    }

    @Test
    fun dayPartSplitsAtNoonAndEvening() {
        assertEquals(DayPart.MORNING, dayPart(0))
        assertEquals(DayPart.MORNING, dayPart(11 * 60 + 59))
        assertEquals(DayPart.AFTERNOON, dayPart(12 * 60))
        assertEquals(DayPart.AFTERNOON, dayPart(17 * 60 + 59))
        assertEquals(DayPart.EVENING, dayPart(18 * 60))
        assertEquals(DayPart.EVENING, dayPart(23 * 60 + 45))
    }

    @Test
    fun todayGroupsKeepUntimedFirstAndSkipEmptyParts() {
        val minutes = listOf<Int?>(20 * 60, null, 9 * 60, null, 13 * 60, 8 * 60)
        assertEquals(
            listOf(
                TodayGroup(null, listOf(1, 3)),
                TodayGroup("上午", listOf(5, 2)),
                TodayGroup("下午", listOf(4)),
                TodayGroup("晚上", listOf(0)),
            ),
            todayGroups(minutes),
        )
        assertEquals(listOf(TodayGroup("晚上", listOf(0))), todayGroups(listOf(18 * 60)))
        assertEquals(emptyList<TodayGroup>(), todayGroups(emptyList()))
    }

    @Test
    fun upcomingHeadingUsesTomorrowOrShortWeekday() {
        val today = LocalDate.of(2026, 11, 18)
        assertEquals("明天", upcomingHeading(today.plusDays(1), today))
        assertEquals("11月20日 周五", upcomingHeading(LocalDate.of(2026, 11, 20), today))
        assertEquals("2027年1月2日 周六", upcomingHeading(LocalDate.of(2027, 1, 2), today))
    }

    @Test
    fun overdueLabelIsOnlyAPastOnceDate() {
        val today = LocalDate.of(2026, 11, 18)
        assertEquals("昨天", overdueLabel(Repeat.ONCE, today.minusDays(1), today))
        assertEquals("11月16日", overdueLabel(Repeat.ONCE, today.minusDays(2), today))
        assertEquals("2025年11月18日", overdueLabel(Repeat.ONCE, today.minusYears(1), today))
        assertNull(overdueLabel(Repeat.ONCE, today, today))
        assertNull(overdueLabel(Repeat.ONCE, null, today))
        assertNull(overdueLabel(Repeat.DAILY, today.minusDays(1), today))
    }

    @Test
    fun listSubtitleDropsTheClock() {
        assertEquals("每天", listSubtitle("每天 · 8:00", "8:00"))
        assertNull(listSubtitle("8:00", "8:00"))
        assertEquals("昨天 · 生活", listSubtitle("昨天 · 生活 · 8:00", "8:00"))
    }

    @Test
    fun movesSkipTonightAfterEight() {
        val today = LocalDate.of(2026, 11, 18)
        assertEquals(listOf(OnceMove.TONIGHT, OnceMove.TOMORROW, OnceMove.WEEKEND, OnceMove.NEXT_WEEK), availableMoves(java.time.LocalTime.of(19, 59)))
        assertEquals(listOf(OnceMove.TOMORROW, OnceMove.WEEKEND, OnceMove.NEXT_WEEK), availableMoves(java.time.LocalTime.of(20, 0)))
        assertEquals(today to 20 * 60, moveTarget(today, OnceMove.TONIGHT))
        assertEquals(LocalDate.of(2026, 11, 21) to null, moveTarget(today, OnceMove.WEEKEND))
        assertEquals(LocalDate.of(2026, 11, 23) to null, moveTarget(today, OnceMove.NEXT_WEEK))
    }

    @Test
    fun reminderFiresAtTheNextFutureTime() {
        val today = LocalDate.of(2026, 11, 18)
        val daily = Draft("吃药", Repeat.DAILY, null, null, null, minutes = 8 * 60)
        assertEquals(
            today.atTime(8, 0),
            nextReminder(daily, today, nowMinutes = 7 * 60, periodDone = false, yearDone = false),
        )
        assertEquals(
            today.plusDays(1).atTime(8, 0),
            nextReminder(daily, today, nowMinutes = 9 * 60, periodDone = false, yearDone = false),
        )
        val once = Draft("报告", Repeat.ONCE, today.plusDays(2), null, null, minutes = 15 * 60)
        assertEquals(
            today.plusDays(2).atTime(15, 0),
            nextReminder(once, today, nowMinutes = 10 * 60, periodDone = false, yearDone = false),
        )
        assertNull(nextReminder(once.copy(dueDate = today.minusDays(1)), today, 10 * 60, false, false))
        val yearly = Draft("回家", Repeat.YEARLY, null, 1, 2, minutes = 9 * 60)
        assertEquals(
            LocalDate.of(2027, 1, 2).atTime(9, 0),
            nextReminder(yearly, today, nowMinutes = 0, periodDone = false, yearDone = false),
        )
    }

    @Test
    fun matchesQueryIncludesCategoryLabel() {
        assertTrue(matchesQuery("日常任务", "", "游戏", categoryLabel = "游戏"))
        assertFalse(matchesQuery("日常任务", "", "牛马", categoryLabel = "游戏"))
    }

    @Test
    fun availableMovesForFiltersRedundantTargets() {
        val today = LocalDate.of(2026, 11, 18)
        val evening = java.time.LocalTime.of(19, 0)
        assertEquals(
            listOf(OnceMove.TONIGHT, OnceMove.WEEKEND, OnceMove.NEXT_WEEK),
            availableMovesFor(evening, today, currentDue = today.plusDays(1), currentMinutes = null),
        )
        assertEquals(
            listOf(OnceMove.TOMORROW, OnceMove.WEEKEND, OnceMove.NEXT_WEEK),
            availableMovesFor(evening, today, currentDue = today, currentMinutes = 20 * 60),
        )
    }

    @Test
    fun widgetFitRowsAccountsForTimedRowHeightsAndOverflow() {
        assertEquals(WidgetFit(0, 0, false), widgetFitRows(170, emptyList()))
        assertEquals(WidgetFit(1, 0, false), widgetFitRows(90, listOf(34)))
        assertEquals(WidgetFit(3, 0, false), widgetFitRows(165, listOf(34, 34, 34), hasTabs = true))
        assertEquals(WidgetFit(3, 0, false), widgetFitRows(0, listOf(34, 34, 34), hasTabs = true))
        assertEquals(WidgetFit(3, 2, false), widgetFitRows(175, listOf(34, 34, 34, 34, 34), hasTabs = true))
        assertEquals(WidgetFit(3, 2, true), widgetFitRows(195, listOf(34, 34, 34, 34, 34), hasTabs = true))
        assertEquals(WidgetFit(3, 0, false), widgetFitRows(145, listOf(34, 34, 34), hasTabs = false))
    }

    @Test
    fun widgetTitleMaxWidthDpLeavesRoomForTimePillAndMascot() {
        assertEquals(72, widgetTitleMaxWidthDp(232, hasMascotPad = true, badgeText = "12:30"))
        assertEquals(120, widgetTitleMaxWidthDp(280, hasMascotPad = true, badgeText = "12:30"))
        assertEquals(220, widgetTitleMaxWidthDp(280, hasMascotPad = false, badgeText = null))
    }

    @Test
    fun nextUncompletedReminderSkipsAlreadyCompletedFutureOccurrences() {
        val today = LocalDate.of(2026, 11, 18)
        val daily = Draft("吃药", Repeat.DAILY, null, null, null, minutes = 8 * 60)
        assertEquals(
            today.plusDays(2).atTime(8, 0),
            nextUncompletedReminder(daily, today, nowMinutes = 9 * 60, setOf(today.plusDays(1).toString())),
        )
        val mask = weekdayBit(DayOfWeek.WEDNESDAY) or weekdayBit(DayOfWeek.FRIDAY)
        val weekly = Draft("练琴", Repeat.WEEKLY, null, null, null, minutes = 18 * 60, weekdays = mask)
        val friday = today.plusDays(2)
        assertEquals(
            today.plusDays(7).atTime(18, 0),
            nextUncompletedReminder(weekly, today, nowMinutes = 19 * 60, setOf(friday.toString())),
        )
    }
}
