package app.todo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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

private enum class CyclePicker { CYCLE_LENGTH, PERIOD_LENGTH, REMIND_DAYS, REMIND_CLOCK }

@Composable
fun CycleScreen(model: TodoViewModel) {
    val cycleLoaded by model.cycleLoaded.collectAsStateWithLifecycle()
    val spans by model.periods.collectAsStateWithLifecycle()
    val todayBundle by model.today.collectAsStateWithLifecycle()
    val today = todayBundle.date
    if (!cycleLoaded) {
        Column(Modifier.fillMaxSize()) {
            NavBar(backLabel = "今天", onBack = model::openToday)
            Text(
                text = "经期",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
            )
        }
        return
    }
    val projection = projectCycle(spans, model.cycleSettings, today)
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    var monthStr by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    var activePicker by rememberSaveable { mutableStateOf<CyclePicker?>(null) }
    var showAllRecords by rememberSaveable { mutableStateOf(false) }
    val month = YearMonth.parse(monthStr)
    val haptics = LocalHapticFeedback.current

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        NavBar(backLabel = "今天", onBack = model::openToday)
        Text(
            text = "经期",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
        )
        StatusCard(projection, today, dark, model)
        if (spans.isNotEmpty() && (model.notifyStatus.missingNotification || model.notifyStatus.missingExactAlarm)) {
            Spacer(Modifier.height(12.dp))
            InsetCard {
                SettingRow(
                    label = "提醒权限未开启",
                    value = "去开启",
                    showChevron = true,
                    onClick = { model.openNotifyPrompt(context) },
                )
            }
        }
        CycleMonth(
            month = month,
            projection = projection,
            today = today,
            dark = dark,
            onMonth = { monthStr = it.toString() },
            onBackToCurrentMonth = { monthStr = YearMonth.from(today).toString() },
            onDay = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                model.togglePeriod(it)
            },
            modifier = Modifier.padding(top = 16.dp),
        )
        GroupLabel("周期", Modifier.padding(top = 18.dp))
        SettingsCard(model = model, onOpenPicker = { activePicker = it })
        if (spans.isNotEmpty()) {
            val sortedSpans = spans.sortedByDescending { it.start }
            val displayedSpans = if (showAllRecords) sortedSpans else sortedSpans.take(8)
            GroupLabel("记录", Modifier.padding(top = 18.dp))
            InsetCard {
                displayedSpans.forEachIndexed { index, span ->
                    if (index > 0) Hairline(startPadding = 16.dp)
                    SettingRow(
                        label = periodRecordLabel(span, today),
                        showChevron = true,
                        onClick = { monthStr = YearMonth.from(span.start).toString() },
                    )
                }
                if (sortedSpans.size > 8) {
                    Hairline(startPadding = 16.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { showAllRecords = !showAllRecords },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (showAllRecords) "收起" else "查看全部 (${sortedSpans.size})",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }

    when (activePicker) {
        CyclePicker.CYCLE_LENGTH -> {
            val options = remember { (15..90).map { "$it 天" } }
            WheelPickerSheet(
                title = "周期长度",
                items = options,
                initialIndex = (model.cycleSettings.cycleLength - 15).coerceIn(0, options.lastIndex),
                onConfirm = {
                    model.updateCycleLength(15 + it)
                    activePicker = null
                },
                onDismiss = { activePicker = null },
            )
        }
        CyclePicker.PERIOD_LENGTH -> {
            val options = remember { (1..15).map { "$it 天" } }
            WheelPickerSheet(
                title = "经期长度",
                items = options,
                initialIndex = (model.cycleSettings.periodLength - 1).coerceIn(0, options.lastIndex),
                onConfirm = {
                    model.updatePeriodLength(1 + it)
                    activePicker = null
                },
                onDismiss = { activePicker = null },
            )
        }
        CyclePicker.REMIND_DAYS -> {
            val options = remember { (0..7).map { if (it == 0) "当天" else "提前 $it 天" } }
            WheelPickerSheet(
                title = "提前提醒",
                items = options,
                initialIndex = model.cycleSettings.remindDaysBefore.coerceIn(0, 7),
                onConfirm = {
                    model.updateRemindDays(it)
                    activePicker = null
                },
                onDismiss = { activePicker = null },
            )
        }
        CyclePicker.REMIND_CLOCK -> {
            ClockPickerSheet(
                title = "提醒时间",
                initialMinutes = model.cycleSettings.remindMinutes,
                onConfirm = {
                    model.updateRemindMinutes(it)
                    activePicker = null
                },
                onDismiss = { activePicker = null },
            )
        }
        null -> Unit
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
            val haptics = LocalHapticFeedback.current
            Hairline(startPadding = 16.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (projection.periodOpen) model.endPeriod() else model.startPeriod()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (projection.periodOpen) "经期结束" else "经期开始",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
            }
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
    onBackToCurrentMonth: () -> Unit,
    onDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fertile = fertileDays(projection)
    val isCurrentMonth = month == YearMonth.from(today)
    InsetCard(modifier) {
        Column(Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 10.dp)) {
            CalendarMonthGrid(
                month = month,
                length = month.lengthOfMonth(),
                onMonth = onMonth,
                cellHeight = 48.dp,
            ) { _, date ->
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendRow(dark = dark, modifier = Modifier.weight(1f))
                if (!isCurrentMonth) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clickable(onClick = onBackToCurrentMonth)
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "回到本月",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendRow(dark: Boolean, modifier: Modifier = Modifier) {
    val actualColor = Color(0xFFC01048)
    val predictedColor = if (dark) Color(0xFF5A2A38) else Color(0xFFFDE0E8)
    val fertileColor = if (dark) Color(0xFF42222C) else Color(0xFFFBE9EE)
    val dotColor = periodInk(dark)
    Column(modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendItem(dotColor = actualColor, label = "经期")
            LegendItem(dotColor = predictedColor, label = "预测")
            LegendItem(dotColor = fertileColor, label = "易孕")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
                Text(
                    text = "排卵日",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
        Text(
            text = "点日期可以修改经期记录",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun LegendItem(dotColor: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(dotColor))
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            modifier = Modifier.padding(start = 4.dp),
        )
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
    val isToday = date == today
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics { contentDescription = description }
            .then(if (canEdit) Modifier.clickable { onDay(date) } else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(
                    when {
                        actual -> Color(0xFFC01048)
                        predicted -> if (dark) Color(0xFF5A2A38) else Color(0xFFFDE0E8)
                        fertile && !actual -> if (dark) Color(0xFF42222C) else Color(0xFFFBE9EE)
                        else -> Color.Transparent
                    },
                )
                .then(
                    if (isToday && !actual) {
                        Modifier.border(1.2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                fontSize = 15.sp,
                fontWeight = if (actual || isToday) FontWeight.SemiBold else FontWeight.Normal,
                color = when {
                    actual -> Color.White
                    predicted -> if (dark) Color(0xFFFFC2CE) else Color(0xFFC01048)
                    isToday -> MaterialTheme.colorScheme.primary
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
private fun SettingsCard(model: TodoViewModel, onOpenPicker: (CyclePicker) -> Unit) {
    val settings = model.cycleSettings
    InsetCard {
        SettingRow("周期长度", "${settings.cycleLength} 天", showChevron = true) {
            onOpenPicker(CyclePicker.CYCLE_LENGTH)
        }
        Hairline(startPadding = 16.dp)
        SettingRow("经期长度", "${settings.periodLength} 天", showChevron = true) {
            onOpenPicker(CyclePicker.PERIOD_LENGTH)
        }
        Hairline(startPadding = 16.dp)
        SettingRow(
            "提前提醒",
            if (settings.remindDaysBefore == 0) "当天" else "${settings.remindDaysBefore} 天",
            showChevron = true,
        ) {
            onOpenPicker(CyclePicker.REMIND_DAYS)
        }
        Hairline(startPadding = 16.dp)
        SettingRow("提醒时间", clockLabel(settings.remindMinutes), showChevron = true) {
            onOpenPicker(CyclePicker.REMIND_CLOCK)
        }
        Hairline(startPadding = 16.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { model.updateOvulationRemind(!settings.ovulationRemind) }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "排卵日提醒",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 17.sp,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = settings.ovulationRemind,
                onCheckedChange = model::updateOvulationRemind,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = MaterialTheme.colorScheme.outlineVariant,
                    uncheckedBorderColor = Color.Transparent,
                ),
            )
        }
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
