package app.todo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun MonthCalendar(
    month: YearMonth,
    length: Int,
    selectedMonth: Int?,
    selectedDay: Int?,
    onMonth: (YearMonth) -> Unit,
    onDay: (Int) -> Unit,
) {
    val today = LocalDate.now()
    val offset = month.atDay(1).dayOfWeek.value - 1
    Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Step("上个月") { onMonth(month.minusMonths(1)) }
            Text(
                text = "${month.year}年${month.monthValue}月",
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 17.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Step("下个月") { onMonth(month.plusMonths(1)) }
        }
        Row(Modifier.padding(top = 4.dp)) {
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
                            .height(40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (day in 1..length) {
                            val selected = month.monthValue == selectedMonth && day == selectedDay
                            val isToday = month.year == today.year &&
                                month.monthValue == today.monthValue &&
                                day == today.dayOfMonth
                            Box(
                                Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                    .clickable { onDay(day) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = day.toString(),
                                    fontSize = 15.sp,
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
            }
        }
    }
}

@Composable
private fun Step(label: String, onClick: () -> Unit) {
    Text(
        text = if (label == "上个月") "‹" else "›",
        color = MaterialTheme.colorScheme.primary,
        fontSize = 22.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .semantics { contentDescription = label }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}
