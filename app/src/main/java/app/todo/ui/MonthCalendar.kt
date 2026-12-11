package app.todo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun CalendarMonthGrid(
    month: YearMonth,
    length: Int,
    onMonth: (YearMonth) -> Unit,
    cellHeight: Dp = 44.dp,
    modifier: Modifier = Modifier,
    cellContent: @Composable BoxScope.(day: Int, date: LocalDate) -> Unit,
) {
    val offset = month.atDay(1).dayOfWeek.value - 1
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MonthStep(isPrevious = true) { onMonth(month.minusMonths(1)) }
            Text(
                text = "${month.year}年${month.monthValue}月",
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            MonthStep(isPrevious = false) { onMonth(month.plusMonths(1)) }
        }
        Row(Modifier.padding(top = 4.dp, bottom = 2.dp)) {
            listOf("一", "二", "三", "四", "五", "六", "日").forEach { label ->
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val rows = (offset + length + 6) / 7
        for (row in 0 until rows) {
            Row {
                for (column in 0 until 7) {
                    val day = row * 7 + column - offset + 1
                    Box(
                        Modifier
                            .weight(1f)
                            .height(cellHeight),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (day in 1..length) {
                            val clampedDay = minOf(day, month.lengthOfMonth())
                            cellContent(day, month.atDay(clampedDay))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MonthCalendar(
    month: YearMonth,
    length: Int,
    selectedMonth: Int?,
    selectedDay: Int?,
    today: LocalDate,
    onMonth: (YearMonth) -> Unit,
    onDay: (Int) -> Unit,
    selectedYear: Int? = null,
) {
    CalendarMonthGrid(
        month = month,
        length = length,
        onMonth = onMonth,
        cellHeight = 44.dp,
        modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
    ) { day, _ ->
        val selected = (selectedYear == null || month.year == selectedYear) &&
            month.monthValue == selectedMonth &&
            day == selectedDay
        val isToday = month.year == today.year &&
            month.monthValue == today.monthValue &&
            day == today.dayOfMonth
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clickable { onDay(day) },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = day.toString(),
                    fontSize = 15.sp,
                    fontWeight = if (selected || isToday) FontWeight.SemiBold else FontWeight.Normal,
                    color = when {
                        selected -> Color.White
                        isToday -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                )
            }
        }
    }
}

@Composable
private fun MonthStep(isPrevious: Boolean, onClick: () -> Unit) {
    val label = if (isPrevious) "上个月" else "下个月"
    Box(
        modifier = Modifier
            .size(48.dp)
            .semantics { contentDescription = label }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isPrevious) {
            BackChevron(color = MaterialTheme.colorScheme.primary)
        } else {
            ChevronRight(color = MaterialTheme.colorScheme.primary, width = 8.dp, height = 14.dp)
        }
    }
}
