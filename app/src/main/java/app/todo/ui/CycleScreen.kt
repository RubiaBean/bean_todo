package app.todo.ui

import android.app.AlertDialog
import android.widget.LinearLayout
import android.widget.NumberPicker
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.todo.model.CycleProjection
import app.todo.model.clockLabel
import app.todo.model.cycleStatusDetail
import app.todo.model.cycleStatusTitle
import app.todo.model.fertileLine
import app.todo.model.periodRecordLabel
import app.todo.model.projectCycle
import java.time.LocalDate
import java.time.YearMonth

fun periodInk(dark: Boolean): Color = if (dark) Color(0xFFFF8AA0) else Color(0xFFC01048)

@Composable
fun CycleScreen(model: TodoViewModel) {
    val spans by model.periods.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    val projection = projectCycle(spans, model.cycleSettings, today)
    val dark = isSystemInDarkTheme()
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        BackButton(onClick = model::openToday, label = "今天")
        Text(
            text = "经期",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
        )
        StatusCard(projection, today, dark, model)
        CycleMonth(
            month = month,
            projection = projection,
            today = today,
            dark = dark,
            onMonth = { month = it },
            onDay = { model.togglePeriod(it) },
            modifier = Modifier.padding(top = 16.dp),
        )
        GroupLabel("周期", Modifier.padding(top = 18.dp))
        SettingsCard(model)
        if (spans.isNotEmpty()) {
            GroupLabel("记录", Modifier.padding(top = 18.dp))
            InsetCard {
                spans.sortedByDescending { it.start }.take(8).forEachIndexed { index, span ->
                    if (index > 0) Hairline()
                    Text(
                        text = periodRecordLabel(span, today),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 17.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusCard(
    projection: CycleProjection,
    today: LocalDate,
    dark: Boolean,
    model: TodoViewModel,
) {
    InsetCard {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            Text(
                text = cycleStatusTitle(projection),
                color = if (projection.hasRecord) periodInk(dark) else MaterialTheme.colorScheme.onSurface,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = cycleStatusDetail(projection, today),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 15.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
            fertileLine(projection, today)?.let { line ->
                Text(
                    text = line,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        if (!projection.inPeriod || projection.periodOpen) {
            Hairline()
            Text(
                text = if (projection.periodOpen) "经期结束" else "经期开始",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 17.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable {
                        if (projection.periodOpen) model.endPeriod() else model.startPeriod()
                    }
                    .padding(vertical = 14.dp),
            )
        }
    }
}

@Composable
private fun CycleMonth(
    month: YearMonth,
    projection: CycleProjection,
    today: LocalDate,
    dark: Boolean,
    onMonth: (YearMonth) -> Unit,
    onDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fertile = fertileDays(projection)
    InsetCard(modifier) {
        Column(Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MonthStep("上个月") { onMonth(month.minusMonths(1)) }
                Text(
                    text = "${month.year}年${month.monthValue}月",
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                MonthStep("下个月") { onMonth(month.plusMonths(1)) }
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
            val length = month.lengthOfMonth()
            val offset = month.atDay(1).dayOfWeek.value - 1
            val rows = (offset + length + 6) / 7
            for (row in 0 until rows) {
                Row {
                    for (column in 0 until 7) {
                        val day = row * 7 + column - offset + 1
                        Box(
                            Modifier
                                .weight(1f)
                                .height(48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (day in 1..length) {
                                val date = month.atDay(day)
                                DayCell(
                                    date = date,
                                    today = today,
                                    actual = date in projection.actual,
                                    predicted = date in projection.predicted,
                                    fertile = date in fertile,
                                    ovulation = date == projection.ovulation,
                                    dark = dark,
                                    onDay = onDay,
                                )
                            }
                        }
                    }
                }
            }
            Text(
                text = "实心是经期，浅色是预测，圆点是排卵日。点日期可以修改。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            )
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    today: LocalDate,
    actual: Boolean,
    predicted: Boolean,
    fertile: Boolean,
    ovulation: Boolean,
    dark: Boolean,
    onDay: (LocalDate) -> Unit,
) {
    val description = buildString {
        append("${date.monthValue}月${date.dayOfMonth}日")
        if (actual) append("，经期")
        else if (predicted) append("，预测经期")
        if (ovulation) append("，排卵日")
        else if (fertile && !actual && !predicted) append("，易孕期")
    }
    val canEdit = !date.isAfter(today)
    Column(
        modifier = Modifier
            .semantics { contentDescription = description }
            .then(if (canEdit) Modifier.clickable { onDay(date) } else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(
                    when {
                        actual -> Color(0xFFC01048)
                        predicted -> if (dark) Color(0xFF5A2A38) else Color(0xFFFDE7EC)
                        fertile && !actual -> if (dark) Color(0xFF3A242C) else Color(0xFFFDF2F4)
                        else -> Color.Transparent
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                fontSize = 15.sp,
                color = when {
                    actual -> Color.White
                    predicted -> if (dark) Color(0xFFFFC2CE) else Color(0xFFC01048)
                    date == today -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
        }
        Box(
            Modifier
                .padding(top = 2.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(if (ovulation && !actual) periodInk(dark) else Color.Transparent),
        )
    }
}

@Composable
private fun MonthStep(label: String, onClick: () -> Unit) {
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

@Composable
private fun SettingsCard(model: TodoViewModel) {
    val context = LocalContext.current
    val settings = model.cycleSettings
    InsetCard {
        SettingLine("周期长度", "${settings.cycleLength} 天") {
            showRangePicker(context, "周期长度", 15, 90, settings.cycleLength, model::updateCycleLength)
        }
        Hairline()
        SettingLine("经期长度", "${settings.periodLength} 天") {
            showRangePicker(context, "经期长度", 1, 15, settings.periodLength, model::updatePeriodLength)
        }
        Hairline()
        SettingLine("提前提醒", if (settings.remindDaysBefore == 0) "当天" else "${settings.remindDaysBefore} 天") {
            showRemindPicker(context, settings.remindDaysBefore, model::updateRemindDays)
        }
        Hairline()
        SettingLine("提醒时间", clockLabel(settings.remindMinutes)) {
            showClockPicker(context, settings.remindMinutes, model::updateRemindMinutes)
        }
        Hairline()
        SettingLine("排卵日提醒", if (settings.ovulationRemind) "开" else "关") {
            model.updateOvulationRemind(!settings.ovulationRemind)
        }
    }
}

@Composable
private fun SettingLine(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp, modifier = Modifier.weight(1f))
        Text(value, color = MaterialTheme.colorScheme.primary, fontSize = 17.sp)
    }
}

private fun fertileDays(projection: CycleProjection): Set<LocalDate> {
    val start = projection.fertileStart ?: return emptySet()
    val end = projection.fertileEnd ?: return emptySet()
    val days = LinkedHashSet<LocalDate>()
    var cursor = start
    while (!cursor.isAfter(end)) {
        days += cursor
        cursor = cursor.plusDays(1)
    }
    return days
}

private fun showRangePicker(
    context: android.content.Context,
    title: String,
    min: Int,
    max: Int,
    value: Int,
    onPick: (Int) -> Unit,
) {
    val picker = NumberPicker(context).apply {
        minValue = min
        maxValue = max
        this.value = value.coerceIn(min, max)
        wrapSelectorWheel = false
    }
    val pad = (16 * context.resources.displayMetrics.density).toInt()
    val wrap = LinearLayout(context).apply {
        setPadding(pad, pad, pad, 0)
        addView(picker)
    }
    AlertDialog.Builder(context)
        .setTitle(title)
        .setView(wrap)
        .setPositiveButton("确定") { _, _ -> onPick(picker.value) }
        .setNegativeButton("取消", null)
        .show()
}

private fun showRemindPicker(context: android.content.Context, value: Int, onPick: (Int) -> Unit) {
    val picker = NumberPicker(context).apply {
        minValue = 0
        maxValue = 7
        displayedValues = Array(8) { index -> if (index == 0) "当天" else "提前 $index 天" }
        this.value = value.coerceIn(0, 7)
        wrapSelectorWheel = false
    }
    val pad = (16 * context.resources.displayMetrics.density).toInt()
    val wrap = LinearLayout(context).apply {
        setPadding(pad, pad, pad, 0)
        addView(picker)
    }
    AlertDialog.Builder(context)
        .setTitle("提前提醒")
        .setView(wrap)
        .setPositiveButton("确定") { _, _ -> onPick(picker.value) }
        .setNegativeButton("取消", null)
        .show()
}

private fun showClockPicker(context: android.content.Context, current: Int, onPick: (Int) -> Unit) {
    val hour = NumberPicker(context).apply {
        minValue = 0
        maxValue = 23
        value = current / 60
        wrapSelectorWheel = true
    }
    val minute = NumberPicker(context).apply {
        minValue = 0
        maxValue = 3
        displayedValues = arrayOf("00", "15", "30", "45")
        value = ((current % 60) / 15).coerceIn(0, 3)
        wrapSelectorWheel = true
    }
    val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        val pad = (16 * context.resources.displayMetrics.density).toInt()
        setPadding(pad, pad, pad, 0)
        addView(hour, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(minute, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    }
    AlertDialog.Builder(context)
        .setTitle("提醒时间")
        .setView(row)
        .setPositiveButton("确定") { _, _ -> onPick(hour.value * 60 + minute.value * 15) }
        .setNegativeButton("取消", null)
        .show()
}
