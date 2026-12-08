package app.todo.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CycleTest {
    private val settings = CycleSettings()
    private val today = LocalDate.of(2026, 11, 18)

    @Test
    fun emptyCycleHasNoPrediction() {
        val projection = projectCycle(emptyList(), settings, today)
        assertFalse(projection.hasRecord)
        assertEquals("经期", cycleHomeLabel(projection))
        assertNull(nextCycleAlarm(projection, settings, today.atTime(8, 0)))
    }

    @Test
    fun startingTodayKeepsThePeriodOpen() {
        val spans = startPeriod(emptyList(), today)
        val projection = projectCycle(spans, settings, today)
        assertTrue(projection.periodOpen)
        assertEquals(1, projection.periodDay)
        assertEquals("经期 · 第 1 天", cycleHomeLabel(projection))
        assertEquals(today.plusDays(4), projection.predictedEnd)
        val alarm = nextCycleAlarm(projection, settings, today.atTime(8, 0))
        assertEquals(today.plusDays(4).atTime(9, 0), alarm?.at)
        assertEquals("今天可能是经期结束", alarm?.text)
    }

    @Test
    fun aNewStartDoesNotSwallowThePreviousPeriod() {
        val previous = PeriodSpan(today.minusDays(20), today.minusDays(16))
        val spans = startPeriod(listOf(previous), today)
        assertEquals(2, spans.size)
        assertEquals(previous, spans.first())
        assertNull(spans.last().end)
    }

    @Test
    fun recordedCyclesReplaceTheDefaultLength() {
        val spans = listOf(
            PeriodSpan(LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 5)),
            PeriodSpan(LocalDate.of(2026, 8, 31), LocalDate.of(2026, 9, 4)),
            PeriodSpan(LocalDate.of(2026, 9, 28), LocalDate.of(2026, 10, 2)),
        )
        val projection = projectCycle(spans, settings, today)
        assertEquals(29, projection.cycleLength)
        assertEquals(5, projection.periodLength)
        assertEquals(LocalDate.of(2026, 10, 27), projection.nextStart)
        assertTrue((projection.daysUntil ?: 0) < 0)
        assertEquals("经期 · 推迟 22 天", cycleHomeLabel(projection))
    }

    @Test
    fun reminderComesTheDayBeforeTheNextPeriod() {
        val spans = listOf(PeriodSpan(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 5)))
        val projection = projectCycle(spans, settings, today)
        assertEquals(LocalDate.of(2026, 11, 29), projection.nextStart)
        assertEquals(11, projection.daysUntil)
        val alarm = nextCycleAlarm(projection, settings, today.atTime(8, 0))
        assertEquals(LocalDate.of(2026, 11, 28).atTime(9, 0), alarm?.at)
        assertEquals("经期可能在 11月29日 开始", alarm?.text)
        assertEquals(projection.ovulation?.minusDays(5), projection.fertileStart)
        assertEquals(projection.ovulation?.plusDays(4), projection.fertileEnd)
    }

    @Test
    fun togglingADaySplitsAndExtends() {
        val started = listOf(PeriodSpan(today.minusDays(4), today.minusDays(1)))
        val extended = togglePeriodDay(started, today.minusDays(5), today)
        assertEquals(PeriodSpan(today.minusDays(5), today.minusDays(1)), extended.single())
        val split = togglePeriodDay(extended, today.minusDays(3), today)
        assertEquals(
            listOf(
                PeriodSpan(today.minusDays(5), today.minusDays(4)),
                PeriodSpan(today.minusDays(2), today.minusDays(1)),
            ),
            split,
        )
    }

    @Test
    fun aOneDayGapIsIgnored() {
        val spans = listOf(
            PeriodSpan(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 5)),
            PeriodSpan(LocalDate.of(2026, 9, 6), LocalDate.of(2026, 9, 6)),
            PeriodSpan(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 5)),
        )
        val projection = projectCycle(spans, settings.copy(cycleLength = 30), today)
        assertEquals(25, projection.cycleLength)
    }
}
