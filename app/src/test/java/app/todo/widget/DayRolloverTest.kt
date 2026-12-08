package app.todo.widget

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class DayRolloverTest {
    @Test
    fun rolloverIsJustAfterTheNextMidnight() {
        assertEquals(
            LocalDateTime.of(2026, 11, 28, 0, 0, 5),
            nextDayRollover(LocalDateTime.of(2026, 11, 27, 23, 59)),
        )
        assertEquals(
            LocalDateTime.of(2026, 11, 28, 0, 0, 5),
            nextDayRollover(LocalDateTime.of(2026, 11, 28, 0, 0, 0)),
        )
        assertEquals(
            LocalDateTime.of(2026, 11, 29, 0, 0, 5),
            nextDayRollover(LocalDateTime.of(2026, 11, 28, 0, 0, 5)),
        )
    }

    @Test
    fun refreshFollowsTheNextTimedTodo() {
        val afternoon = LocalDateTime.of(2026, 11, 27, 15, 0)
        val clocks = listOf(
            WidgetClock(minutes = 18 * 60, leadMinutes = 60),
            WidgetClock(minutes = 21 * 60, leadMinutes = null),
        )
        assertEquals(LocalDateTime.of(2026, 11, 27, 17, 0, 5), nextWidgetRefresh(clocks, afternoon))
        assertEquals(
            LocalDateTime.of(2026, 11, 27, 20, 0, 5),
            nextWidgetRefresh(clocks, LocalDateTime.of(2026, 11, 27, 17, 30)),
        )
        assertEquals(
            LocalDateTime.of(2026, 11, 28, 0, 0, 5),
            nextWidgetRefresh(clocks, LocalDateTime.of(2026, 11, 27, 20, 30)),
        )
    }
}
